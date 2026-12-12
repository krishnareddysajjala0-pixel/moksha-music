(() => {
  const urlParamBase = new URLSearchParams(window.location.search).get("apiBase");
  const state = {
    apiBase: (urlParamBase || localStorage.getItem("thraitha_api_base") || "").trim().replace(/\/+$/, ""),
    books: [],
    activeBook: null,
    readerChunks: [],
    readerToc: [],
    highlightedChunk: null,
    fontSizePx: 18,
    isAsking: false,
    isListening: false,
    // Audio playback state
    playback: {
      isActive: false,
      isPlaying: false,
      isBookMode: false,
      bookId: null,
      bookTitle: "",
      chunkIndex: 0,
      totalChunks: 0,
      rate: 1.0,
      sentences: [],
      sentenceCursor: 0,
      loadedMap: new Map(),
      sessionId: 0,
      currentAudio: null,
      audioUrlCache: new Map(),
      abortCtrl: null,
    },
    voiceEngine: localStorage.getItem("thraitha_voice_engine") || "server",
    geminiVoice: localStorage.getItem("thraitha_gemini_voice") || "Kore",
    geminiKey: (localStorage.getItem("thraitha_gemini_api_key") || "").trim(),
    selectedVoiceUri: localStorage.getItem("thraitha_voice_uri") || "",
    standaloneMode: false,
  };

  function standalone() {
    return window.GranthaluStandalone;
  }

  function useServerNeuralTts() {
    return state.voiceEngine === "server" && (!state.standaloneMode || standalone()?.isAiReady(state.geminiKey));
  }

  // DOM helpers
  const $ = (id) => document.getElementById(id);

  function apiUrl(path) {
    return `${state.apiBase}${path}`;
  }

  function showBanner(msg) {
    $("banner-text").textContent = msg;
    $("banner").classList.remove("hidden");
  }

  function hideBanner() {
    $("banner").classList.add("hidden");
  }

  function switchMobileTab(target) {
    document.querySelectorAll(".panel").forEach((el) => {
      el.classList.toggle("active-mobile", el.dataset.tab === target);
    });
    document.querySelectorAll(".nav-btn").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.target === target);
    });
  }

  async function fetchJsonWithTimeout(path, timeoutMs = 2500) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const res = await fetch(apiUrl(path), { signal: ctrl.signal });
      const data = await res.json().catch(() => null);
      if (!res.ok || !data || typeof data !== "object") {
        throw new Error(`HTTP ${res.status}`);
      }
      return data;
    } finally {
      clearTimeout(timer);
    }
  }

  async function apiJson(path, options = {}) {
    const res = await fetch(apiUrl(path), options);
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data.detail || `HTTP ${res.status}`);
    }
    return data;
  }

  async function fetchBookDetail(bookId) {
    if (state.standaloneMode) return standalone().getBook(bookId);
    return apiJson(`/api/books/${bookId}`);
  }

  async function fetchBookChunks(bookId, offset, limit) {
    if (state.standaloneMode) return standalone().getBookChunks(bookId, offset, limit);
    return apiJson(`/api/books/${bookId}/chunks?offset=${offset}&limit=${limit}`);
  }

  // Health & Library loading (auto-detects Backend Server vs Web Standalone 99-book bundle)
  async function loadHealthAndBooks() {
    const query = $("library-search").value.trim();
    let backendOk = false;
    try {
      const health = await fetchJsonWithTimeout("/api/health", state.apiBase ? 3500 : 2000);
      if (health.status === "ok" && typeof health.books_count === "number") {
        backendOk = true;
        state.standaloneMode = false;
        const booksRes = await apiJson(`/api/books?q=${encodeURIComponent(query)}`);
        const aiMode = health.gemini_configured ? "Gemini AI సిద్ధం" : "కీవర్డ్ సెర్చ్ మోడ్";
        $("status-subtitle").textContent = `${health.books_count} గ్రంథాలు • ${aiMode}`;
        state.books = booksRes.books || [];
        renderBooksList();
        hideBanner();
      }
    } catch {
      backendOk = false;
    }

    if (backendOk) return;

    if (!standalone()) {
      $("status-subtitle").textContent = "సర్వర్‌కు కనెక్ట్ కాలేదు";
      showBanner("బ్యాకెండ్ లేదా ఆఫ్‌లైన్ గ్రంథాల డేటా అందుబాటులో లేదు.");
      return;
    }

    try {
      state.standaloneMode = true;
      await Promise.all([
        standalone().checkEdgeConfig(),
        standalone().ensureReady((msg) => {
          $("status-subtitle").textContent = msg;
        }),
      ]);
      const stats = standalone().getStats();
      state.books = standalone().listBooks(query);
      let modeLabel = "ఆఫ్‌లైన్ శోధన (AI కోసం ⚙ లో Key ఇవ్వండి)";
      if (standalone().hasEdgeGemini()) modeLabel = "Gemini Cloud AI సిద్ధం";
      else if (state.geminiKey) modeLabel = "Web Gemini AI సిద్ధం";
      $("status-subtitle").textContent = `${stats.booksCount} గ్రంథాలు • ${modeLabel}`;
      renderBooksList();
      hideBanner();
    } catch (err) {
      $("status-subtitle").textContent = "గ్రంథాలు లోడ్ కాలేదు";
      showBanner(`గ్రంథాల డేటా లోడ్ సమస్య: ${err.message}`);
    }
  }

  async function searchBooks(query) {
    try {
      if (state.standaloneMode) {
        state.books = standalone().listBooks(query);
        renderBooksList();
        return;
      }
      const res = await apiJson(`/api/books?q=${encodeURIComponent(query.trim())}`);
      state.books = res.books || [];
      renderBooksList();
    } catch (err) {
      showBanner(`పుస్తకాల శోధన విఫలమైంది: ${err.message}`);
    }
  }

  function renderBooksList() {
    const container = $("books-list");
    container.replaceChildren();
    if (!state.books.length) {
      const empty = document.createElement("p");
      empty.className = "helper-text";
      empty.textContent = "పుస్తకాలు ఏవీ దొరకలేదు.";
      container.appendChild(empty);
      return;
    }

    const frag = document.createDocumentFragment();
    for (const book of state.books) {
      const card = document.createElement("div");
      card.className = "book-card" + (state.activeBook?.id === book.id ? " selected" : "");
      card.addEventListener("click", () => openBook(book, 0, false));

      const left = document.createElement("div");
      const title = document.createElement("div");
      title.className = "book-card-title";
      const prefix = book.book_number != null ? `${book.book_number}) ` : "";
      title.textContent = `${prefix}${book.title_te}`;

      const meta = document.createElement("div");
      meta.className = "book-card-meta";
      meta.textContent = `${book.total_chunks} భాగాలు • ${(book.source_type || "txt").toUpperCase()}`;

      left.append(title, meta);

      const listenBtn = document.createElement("button");
      listenBtn.type = "button";
      listenBtn.className = "book-listen-btn";
      listenBtn.title = "బిగ్గరగా చదువు";
      listenBtn.textContent = "🔊";
      listenBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        unlockAudioElement();
        openBook(book, 0, true);
      });

      card.append(left, listenBtn);
      frag.appendChild(card);
    }
    container.appendChild(frag);
  }

  // Chat UI
  function appendMessage({ isUser, text, spokenReply = "", references = [] }) {
    const list = $("chat-messages");
    const wrap = document.createElement("div");
    wrap.className = `msg-wrap ${isUser ? "user" : "ai"}`;

    const bubble = document.createElement("div");
    bubble.className = "bubble";
    const body = document.createElement("div");
    body.textContent = text;
    bubble.appendChild(body);

    if (!isUser) {
      const actions = document.createElement("div");
      actions.className = "bubble-actions";
      const speakBtn = document.createElement("button");
      speakBtn.type = "button";
      speakBtn.className = "speak-inline-btn";
      speakBtn.textContent = "🔊 వినండి";
      speakBtn.addEventListener("click", () => speakReply(spokenReply || text));
      actions.appendChild(speakBtn);
      bubble.appendChild(actions);
    }

    wrap.appendChild(bubble);

    if (references && references.length > 0) {
      const hdr = document.createElement("div");
      hdr.className = "refs-header";
      hdr.textContent = `గ్రంథ రిఫరెన్సులు (${references.length}):`;
      wrap.appendChild(hdr);

      for (const ref of references) {
        const refCard = document.createElement("button");
        refCard.type = "button";
        refCard.className = "ref-card";
        refCard.addEventListener("click", () => {
          openBookById(ref.book_id, ref.chunk_index, false);
        });

        const t = document.createElement("div");
        t.className = "ref-title";
        const num = ref.book_number != null ? `${ref.book_number}) ` : "";
        t.textContent = `${num}${ref.book_title}`;

        const locParts = [ref.heading, ref.page_label].filter(Boolean);
        if (locParts.length) {
          const loc = document.createElement("div");
          loc.className = "ref-loc";
          loc.textContent = locParts.join(" • ");
          refCard.appendChild(t);
          refCard.appendChild(loc);
        } else {
          refCard.appendChild(t);
        }

        const exc = document.createElement("div");
        exc.className = "ref-excerpt";
        exc.textContent = ref.excerpt;
        refCard.appendChild(exc);

        wrap.appendChild(refCard);
      }
    }

    list.appendChild(wrap);
    list.scrollTop = list.scrollHeight;
  }

    // Sync initial Dark/Light theme with Moksha Music
    const THEME_KEY = "moksha_music_theme_v1";
    function applyTheme(mode) {
      const isLight = mode === "light";
      document.body.classList.toggle("light", isLight);
      const btn = $("theme-toggle-btn");
      if (btn) btn.textContent = isLight ? "🌙" : "☀️";
      localStorage.setItem(THEME_KEY, isLight ? "light" : "dark");
    }

    // Unlock single persistent <audio> element inside synchronous tap handler (required on iOS Safari)
    const SILENT_WAV_URI = "data:audio/wav;base64,UklGRigAAABXQVZFZm10IBIAAAABAAEARKwAAIhYAQACABAAAABkYXRhAgAAAAEA";
    function getPlayerEl() {
      return $("tts-audio-el");
    }
    function unlockAudioElement() {
      const el = getPlayerEl();
      if (!el || el.dataset.unlocked === "1") return;
      el.dataset.unlocked = "pending";
      el.src = SILENT_WAV_URI;
      const pr = el.play();
      if (pr && pr.then) {
        pr.then(() => {
          el.pause();
          el.currentTime = 0;
          el.dataset.unlocked = "1";
        }).catch(() => {
          el.dataset.unlocked = "";
        });
      }
    }

    const PLAY_SVG_PATH = "M8 5v14l11-7z";
    const PAUSE_SVG_PATH = "M6 19h4V5H6v14zm8-14v14h4V5h-4z";

    async function askQuestion(rawQ) {
      unlockAudioElement();
      const q = (rawQ ?? $("question-input").value).trim();
    if (!q || state.isAsking) return;

    $("question-input").value = "";
    state.isAsking = true;
    $("send-btn").disabled = true;
    appendMessage({ isUser: true, text: q });

    const typing = document.createElement("div");
    typing.className = "helper-text";
    typing.textContent = "99 గ్రంథాలలో వెతుకుతున్నాను...";
    $("chat-messages").appendChild(typing);
    $("chat-messages").scrollTop = $("chat-messages").scrollHeight;

    try {
      const res = state.standaloneMode
        ? await standalone().askQuestion(q, state.geminiKey, 12)
        : await apiJson("/api/ask", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ question: q, top_k: 12 }),
          });
      typing.remove();

      appendMessage({
        isUser: false,
        text: res.answer_telugu,
        spokenReply: res.spoken_reply,
        references: res.references || [],
      });

      if (res.intent === "read_book" && res.read_book_id != null) {
        await openBookById(res.read_book_id, res.read_start_chunk || 0, true);
      } else if ($("auto-speak-toggle").checked && res.spoken_reply) {
        speakReply(res.spoken_reply);
      }
    } catch (err) {
      typing.remove();
      appendMessage({
        isUser: false,
        text: `సమాధానం పొందడంలో సమస్య వచ్చింది: ${err.message}`,
      });
    } finally {
      state.isAsking = false;
      $("send-btn").disabled = false;
    }
  }

  // Reader logic
  async function openBookById(bookId, targetChunk = 0, autoPlay = false) {
    if (autoPlay) unlockAudioElement();
    let book = state.books.find((b) => b.id === bookId);
    if (!book) {
      try {
        const detail = await fetchBookDetail(bookId);
        book = detail.book;
      } catch (err) {
        showBanner(`పుస్తకం లోడ్ కాలేదు: ${err.message}`);
        return;
      }
    }
    await openBook(book, targetChunk, autoPlay);
  }

  async function openBook(book, targetChunk = 0, autoPlay = false) {
    if (autoPlay) unlockAudioElement();
    state.activeBook = book;
    state.highlightedChunk = targetChunk;
    switchMobileTab("reader");
    renderBooksList();

    $("reader-title").textContent = book.title_te;
    $("reader-meta").textContent = `మొత్తం ${book.total_chunks} భాగాలు`;
    $("listen-book-btn").classList.remove("hidden");

    const offset = Math.max(0, targetChunk - 2);
    try {
      const [bookRes, chunksRes] = await Promise.all([
        fetchBookDetail(book.id),
        fetchBookChunks(book.id, offset, 30),
      ]);
      state.readerToc = bookRes.toc || [];
      state.readerChunks = chunksRes.chunks || [];
      $("toc-btn").classList.toggle("hidden", state.readerToc.length === 0);
      renderReaderChunks();

      if (autoPlay) {
        startBookAudio(book, targetChunk);
      }
    } catch (err) {
      showBanner(`పుస్తక భాగాలు లోడ్ కాలేదు: ${err.message}`);
    }
  }

  async function loadMoreChunks() {
    if (!state.activeBook || !state.readerChunks.length) return;
    const nextOffset = state.readerChunks[state.readerChunks.length - 1].chunk_index + 1;
    if (nextOffset >= state.activeBook.total_chunks) return;

    try {
      const res = await fetchBookChunks(state.activeBook.id, nextOffset, 30);
      const seen = new Set(state.readerChunks.map((c) => c.chunk_index));
      for (const ch of res.chunks || []) {
        if (!seen.has(ch.chunk_index)) state.readerChunks.push(ch);
      }
      renderReaderChunks();
    } catch (err) {
      showBanner(`తర్వాతి భాగాలు లోడ్ కాలేదు: ${err.message}`);
    }
  }

  function renderReaderChunks() {
    const container = $("reader-content");
    container.replaceChildren();
    if (!state.activeBook) return;

    const focusIdx =
      state.playback.isBookMode && state.playback.bookId === state.activeBook.id
        ? state.playback.chunkIndex
        : state.highlightedChunk;

    let focusNode = null;
    const frag = document.createDocumentFragment();
    for (const ch of state.readerChunks) {
      const card = document.createElement("article");
      const isHi = focusIdx === ch.chunk_index;
      card.className = "chunk-card" + (isHi ? " highlighted" : "");
      card.dataset.chunkIndex = String(ch.chunk_index);

      const top = document.createElement("div");
      top.className = "chunk-top";

      const label = document.createElement("div");
      label.className = "chunk-label";
      const parts = [`భాగం ${ch.chunk_index + 1}`, ch.heading, ch.page_label].filter(Boolean);
      label.textContent = parts.join(" • ");

      const playBtn = document.createElement("button");
      playBtn.type = "button";
      playBtn.className = "chunk-play-btn";
      playBtn.textContent = "▶ ఇక్కడి నుండి";
      playBtn.addEventListener("click", () => startBookAudio(state.activeBook, ch.chunk_index));

      top.append(label, playBtn);

      const body = document.createElement("div");
      body.className = "chunk-body";
      body.style.fontSize = `${state.fontSizePx}px`;
      body.textContent = ch.content;

      card.append(top, body);
      frag.appendChild(card);
      if (isHi) focusNode = card;
    }

    const lastIdx = state.readerChunks.length
      ? state.readerChunks[state.readerChunks.length - 1].chunk_index
      : -1;
    if (lastIdx + 1 < state.activeBook.total_chunks) {
      const moreBtn = document.createElement("button");
      moreBtn.type = "button";
      moreBtn.className = "load-more-btn";
      moreBtn.textContent = "తర్వాతి భాగాలు లోడ్ చేయి";
      moreBtn.addEventListener("click", loadMoreChunks);
      frag.appendChild(moreBtn);
    }

    container.appendChild(frag);
    if (focusNode) {
      focusNode.scrollIntoView({ behavior: "smooth", block: "nearest" });
    }
  }

  // Voice Input: Web Speech API (te-IN) with MediaRecorder + /api/stt fallback
  let recognition = null;
  let mediaRecorder = null;
  let mediaStream = null;
  let recordedChunks = [];

  async function startServerAudioRecording() {
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      showBanner("ఈ బ్రౌజర్‌లో మైక్రోఫోన్ రికార్డింగ్ అందుబాటులో లేదు.");
      return;
    }
    try {
      mediaStream = await navigator.mediaDevices.getUserMedia({ audio: true });
      recordedChunks = [];
      mediaRecorder = new MediaRecorder(mediaStream);
      mediaRecorder.ondataavailable = (ev) => {
        if (ev.data && ev.data.size > 0) recordedChunks.push(ev.data);
      };
      mediaRecorder.onstop = async () => {
        mediaStream?.getTracks().forEach((t) => t.stop());
        mediaStream = null;
        state.isListening = false;
        $("mic-btn").classList.remove("listening");
        const blob = new Blob(recordedChunks, { type: mediaRecorder.mimeType || "audio/webm" });
        if (blob.size < 400) return;

        showBanner("తెలుగు వాయిస్ గుర్తింపు జరుగుతోంది...");
        try {
          let res;
          if (state.standaloneMode) {
            const text = await standalone().transcribeAudio(blob, state.geminiKey);
            res = { text };
          } else {
            const form = new FormData();
            form.append("audio", blob, "question.webm");
            res = await apiJson("/api/stt", { method: "POST", body: form });
          }
          hideBanner();
          if (res.text) {
            $("question-input").value = res.text;
            askQuestion(res.text);
          }
        } catch (err) {
          showBanner(`వాయిస్ గుర్తింపులో సమస్య: ${err.message}`);
        }
      };
      state.isListening = true;
      $("mic-btn").classList.add("listening");
      showBanner("తెలుగులో మాట్లాడి, మళ్ళీ మైక్ బటన్ నొక్కండి...");
      mediaRecorder.start();
    } catch (err) {
      state.isListening = false;
      $("mic-btn").classList.remove("listening");
      showBanner(`మైక్రోఫోన్ అనుమతి లేదా సమస్య: ${err.message}`);
    }
  }

  function toggleVoiceInput() {
    if (state.isListening) {
      if (mediaRecorder && mediaRecorder.state === "recording") {
        mediaRecorder.stop();
        return;
      }
      if (recognition) {
        recognition.stop();
        return;
      }
    }

    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec) {
      startServerAudioRecording();
      return;
    }

    recognition = new SpeechRec();
    recognition.lang = "te-IN";
    recognition.interimResults = true;
    recognition.maxAlternatives = 1;

    recognition.onstart = () => {
      state.isListening = true;
      $("mic-btn").classList.add("listening");
    };
    recognition.onend = () => {
      state.isListening = false;
      $("mic-btn").classList.remove("listening");
    };
    recognition.onerror = (ev) => {
      state.isListening = false;
      $("mic-btn").classList.remove("listening");
      if (["network", "language-not-supported", "service-not-allowed"].includes(ev.error)) {
        startServerAudioRecording();
      } else {
        showBanner(`తెలుగు వాయిస్ గుర్తింపులో సమస్య: ${ev.error}`);
      }
    };
    recognition.onresult = (ev) => {
      let transcript = "";
      let isFinal = false;
      for (let i = ev.resultIndex; i < ev.results.length; i++) {
        transcript += ev.results[i][0].transcript;
        if (ev.results[i].isFinal) isFinal = true;
      }
      $("question-input").value = transcript.trim();
      if (isFinal && transcript.trim()) {
        askQuestion(transcript.trim());
      }
    };
    recognition.start();
  }

  // Telugu TTS & Book Read-Aloud (Gemini Neural Server TTS + Browser SpeechSynthesis fallback)
  function syncVoiceSettingsVisibility() {
    const engine = $("voice-engine-select").value || "server";
    $("engine-btn-server")?.classList.toggle("active", engine === "server");
    $("engine-btn-browser")?.classList.toggle("active", engine === "browser");
    const chosenVoice = $("gemini-voice-select").value || "Kore";
    document.querySelectorAll("#gemini-voice-pills .voice-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.voice === chosenVoice);
    });
    $("gemini-voice-wrap").classList.toggle("hidden", engine !== "server");
    $("browser-voice-wrap").classList.toggle("hidden", engine === "server");
    if (engine === "server") {
      $("tts-note").textContent = standalone()?.hasEdgeGemini()
        ? "క్లౌడ్ AI తెలుగు వాయిస్ (Gemini Neural TTS) సిద్ధంగా ఉంది."
        : "సహజమైన AI తెలుగు వాయిస్ (Gemini Neural TTS) వాడబడుతుంది — పైన Gemini API Key ఉండాలి.";
    } else {
      populateVoices();
    }
  }

  function populateVoices() {
    if (!("speechSynthesis" in window)) {
      if ($("voice-engine-select").value === "browser") {
        $("tts-note").textContent = "ఈ బ్రౌజర్‌లో Offline Text-to-Speech సపోర్ట్ లేదు.";
      }
      return;
    }
    const voices = window.speechSynthesis.getVoices();
    const select = $("tts-voice-select");
    select.replaceChildren();

    const telVoices = voices.filter((v) => v.lang.toLowerCase().startsWith("te"));
    const ordered = [...telVoices, ...voices.filter((v) => !v.lang.toLowerCase().startsWith("te"))];
    if (!ordered.length) {
      const opt = document.createElement("option");
      opt.value = "";
      opt.textContent = "బ్రౌజర్ డిఫాల్ట్ వాయిస్";
      select.appendChild(opt);
      if ($("voice-engine-select").value === "browser") {
        $("tts-note").textContent = "వాయిస్‌లు లోడ్ అవుతున్నాయి లేదా OS లో Telugu TTS ప్యాక్ లేదు.";
      }
      return;
    }

    if (!state.selectedVoiceUri && telVoices.length) {
      state.selectedVoiceUri = telVoices[0].voiceURI;
    }

    for (const v of ordered) {
      const opt = document.createElement("option");
      opt.value = v.voiceURI;
      opt.textContent = `${v.name} (${v.lang})`;
      if (v.voiceURI === state.selectedVoiceUri) opt.selected = true;
      select.appendChild(opt);
    }

    if ($("voice-engine-select").value === "browser") {
      $("tts-note").textContent = telVoices.length
        ? `తెలుగు వాయిస్ అందుబాటులో ఉంది (${telVoices[0].name}).`
        : "ఈ పరికరంలో తెలుగు వాయిస్ ప్యాక్ (te-IN) కనబడలేదు. సహజమైన తెలుగు కోసం పైనుండి 'AI తెలుగు వాయిస్ (Gemini Neural)' ఎంచుకోండి.";
    }
  }

  function resolveTtsVoice() {
    if (!("speechSynthesis" in window)) return null;
    const voices = window.speechSynthesis.getVoices();
    if (state.selectedVoiceUri) {
      const picked = voices.find((v) => v.voiceURI === state.selectedVoiceUri);
      if (picked) return picked;
    }
    return voices.find((v) => v.lang.toLowerCase().startsWith("te")) || null;
  }

  function splitSentences(raw) {
    const clean = (raw || "").replace(/[*#_`]+/g, " ").trim();
    if (!clean) return [];
    const neural = useServerNeuralTts();
    const firstLimit = neural ? 115 : 160;
    const maxLen = neural ? 450 : 280;
    const rawParts = clean.split(/(?<=[.?!।\n])\s+/);

    // Break any long sentence on word boundaries; keep clip 0 short for instant ~1s audio start
    const atomic = [];
    for (let idx = 0; idx < rawParts.length; idx++) {
      const s = rawParts[idx].trim();
      if (!s) continue;
      const lim = atomic.length === 0 ? firstLimit : maxLen;
      if (s.length <= lim) {
        atomic.push(s);
      } else {
        let buf = "";
        for (const w of s.split(/\s+/)) {
          const curLim = atomic.length === 0 ? firstLimit : maxLen;
          if (buf && buf.length + w.length + 1 > curLim) {
            atomic.push(buf);
            buf = w;
          } else {
            buf = buf ? `${buf} ${w}` : w;
          }
        }
        if (buf) atomic.push(buf);
      }
    }

    const batches = [];
    let cur = "";
    for (const s of atomic) {
      if (batches.length === 0 && !cur && s.length <= firstLimit) {
        batches.push(s);
        continue;
      }
      const cap = batches.length === 0 ? firstLimit : maxLen;
      if (cur && cur.length + s.length + 1 > cap) {
        batches.push(cur);
        cur = s;
      } else {
        cur = cur ? `${cur} ${s}` : s;
      }
    }
    if (cur) batches.push(cur);
    return batches;
  }

  function updateAudioBar(loadingNote = "") {
    const p = state.playback;
    $("audio-bar").classList.toggle("hidden", !p.isActive);
    if (!p.isActive) return;

    $("audio-title").textContent = p.bookTitle || "తెలుగు ఆడియో";
    $("audio-sub").textContent =
      loadingNote ||
      (p.isBookMode ? `భాగం ${p.chunkIndex + 1} / ${p.totalChunks}` : "AI సమాధానం వినిపిస్తోంది");

    const toggleBtn = $("audio-toggle-btn");
    toggleBtn.classList.toggle("play-on", p.isPlaying);
    toggleBtn.classList.toggle("play-off", !p.isPlaying);
    const iconSvg = $("audio-toggle-icon")?.querySelector("path");
    if (iconSvg) {
      iconSvg.setAttribute("d", p.isPlaying ? PAUSE_SVG_PATH : PLAY_SVG_PATH);
    }
    $("audio-eq-bars")?.classList.toggle("paused", !p.isPlaying || Boolean(loadingNote));
    $("audio-prev-btn").classList.toggle("hidden", !p.isBookMode);
    $("audio-next-btn").classList.toggle("hidden", !p.isBookMode);
    $("speed-pills").classList.toggle("hidden", !p.isBookMode);

    document.querySelectorAll(".speed-pill").forEach((el) => {
      el.classList.toggle("active", Math.abs(parseFloat(el.dataset.rate) - p.rate) < 0.05);
    });
  }

  function stopCurrentOutputOnly() {
    if (state.playback.abortCtrl) {
      state.playback.abortCtrl.abort();
      state.playback.abortCtrl = null;
    }
    const el = getPlayerEl();
    if (el) {
      el.onended = null;
      el.onerror = null;
      el.pause();
    }
    state.playback.currentAudio = null;
    if ("speechSynthesis" in window) {
      window.speechSynthesis.cancel();
    }
  }

  function stopAudio() {
    state.playback.sessionId += 1;
    state.playback.isActive = false;
    state.playback.isPlaying = false;
    state.playback.isBookMode = false;
    stopCurrentOutputOnly();
    for (const urlPromise of state.playback.audioUrlCache.values()) {
      Promise.resolve(urlPromise).then((u) => u && URL.revokeObjectURL(u)).catch(() => {});
    }
    state.playback.audioUrlCache.clear();
    updateAudioBar();
    renderReaderChunks();
  }

  function getServerAudioUrl(text, signal) {
    const key = `${state.standaloneMode ? "direct" : "srv"}::${state.geminiVoice}::${text}`;
    const cache = state.playback.audioUrlCache;
    if (cache.has(key)) {
      return cache.get(key);
    }
    const promise = (state.standaloneMode
      ? standalone()
          .synthesizeSpeech(text, state.geminiVoice, state.geminiKey)
          .then((blob) => URL.createObjectURL(blob))
      : fetch(apiUrl("/api/tts"), {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ text, voice_name: state.geminiVoice }),
          signal,
        }).then(async (res) => {
          if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.detail || `HTTP ${res.status}`);
          }
          const blob = await res.blob();
          return URL.createObjectURL(blob);
        })
    ).catch((err) => {
      cache.delete(key);
      throw err;
    });

    if (cache.size >= 24) {
      const oldestKey = cache.keys().next().value;
      const oldPromise = cache.get(oldestKey);
      cache.delete(oldestKey);
      Promise.resolve(oldPromise).then((u) => u && URL.revokeObjectURL(u)).catch(() => {});
    }
    cache.set(key, promise);
    return promise;
  }

  function speakReply(text) {
    unlockAudioElement();
    const sentences = splitSentences(text);
    if (!sentences.length) return;

    state.playback.sessionId += 1;
    const sid = state.playback.sessionId;
    stopCurrentOutputOnly();

    Object.assign(state.playback, {
      isActive: true,
      isPlaying: true,
      isBookMode: false,
      bookId: null,
      bookTitle: "AI సమాధానం",
      chunkIndex: 0,
      totalChunks: 1,
      sentences,
      sentenceCursor: 0,
    });
    updateAudioBar();
    speakNextSentence(sid);
  }

  async function startBookAudio(book, startChunk = 0) {
    unlockAudioElement();
    state.playback.sessionId += 1;
    const sid = state.playback.sessionId;
    stopCurrentOutputOnly();

    if (state.playback.bookId !== book.id) {
      state.playback.loadedMap.clear();
    }
    for (const ch of state.readerChunks) {
      if (ch.book_id === book.id) state.playback.loadedMap.set(ch.chunk_index, ch);
    }

    Object.assign(state.playback, {
      isActive: true,
      isPlaying: true,
      isBookMode: true,
      bookId: book.id,
      bookTitle: book.title_te,
      chunkIndex: Math.max(0, startChunk),
      totalChunks: book.total_chunks,
      sentences: [],
      sentenceCursor: 0,
    });
    updateAudioBar();
    await loadAndPlayChunk(sid, state.playback.chunkIndex);
  }

  function prefetchUpcomingAudio(chunkIdx, sentenceCursor) {
    if (!useServerNeuralTts()) return;
    const p = state.playback;
    for (let look = 1; look <= 2; look++) {
      if (sentenceCursor + look < p.sentences.length) {
        getServerAudioUrl(p.sentences[sentenceCursor + look]).catch(() => {});
      }
    }
    const nextChunk = p.loadedMap.get(chunkIdx + 1);
    if (nextChunk && sentenceCursor >= p.sentences.length - 2) {
      const nextClips = splitSentences(nextChunk.content);
      if (nextClips.length) {
        getServerAudioUrl(nextClips[0]).catch(() => {});
      }
    }
  }

  async function loadAndPlayChunk(sid, chunkIdx) {
    const p = state.playback;
    if (sid !== p.sessionId || !p.isPlaying) return;

    if (!p.loadedMap.has(chunkIdx)) {
      try {
        const res = await fetchBookChunks(p.bookId, chunkIdx, 20);
        if (sid !== p.sessionId) return;
        p.totalChunks = res.total_chunks;
        for (const ch of res.chunks || []) {
          p.loadedMap.set(ch.chunk_index, ch);
        }
      } catch (err) {
        showBanner(`ఆడియో భాగం లోడ్ కాలేదు: ${err.message}`);
        stopAudio();
        return;
      }
    }

    const target = p.loadedMap.get(chunkIdx);
    if (!target) {
      stopAudio();
      return;
    }

    p.chunkIndex = chunkIdx;
    p.sentences = splitSentences(target.content);
    p.sentenceCursor = 0;

    if (state.activeBook?.id === p.bookId) {
      const hasInView = state.readerChunks.some((c) => c.chunk_index === chunkIdx);
      if (!hasInView) {
        await openBookById(p.bookId, chunkIdx, false);
      } else {
        renderReaderChunks();
      }
    }

    updateAudioBar();
    speakNextSentence(sid);

    if (chunkIdx + 1 < p.totalChunks && !p.loadedMap.has(chunkIdx + 1)) {
      fetchBookChunks(p.bookId, chunkIdx + 1, 20)
        .then((res) => {
          for (const ch of res.chunks || []) p.loadedMap.set(ch.chunk_index, ch);
          prefetchUpcomingAudio(chunkIdx, p.sentenceCursor);
        })
        .catch(() => {});
    } else {
      prefetchUpcomingAudio(chunkIdx, p.sentenceCursor);
    }
  }

  async function speakNextSentence(sid) {
    const p = state.playback;
    if (sid !== p.sessionId || !p.isPlaying) return;

    if (p.sentenceCursor >= p.sentences.length) {
      if (p.isBookMode && p.chunkIndex + 1 < p.totalChunks) {
        setTimeout(() => {
          if (sid === p.sessionId && p.isPlaying) {
            loadAndPlayChunk(sid, p.chunkIndex + 1);
          }
        }, 450);
      } else {
        stopAudio();
      }
      return;
    }

    const sentence = p.sentences[p.sentenceCursor];
    if (useServerNeuralTts()) {
      try {
        updateAudioBar("తెలుగు వాయిస్ తయారవుతోంది...");
        p.abortCtrl = new AbortController();
        const url = await getServerAudioUrl(sentence, p.abortCtrl.signal);
        if (sid !== p.sessionId || !p.isPlaying) return;

        // Prefetch upcoming clips AND next paragraph clip 0 before audio ends
        prefetchUpcomingAudio(p.chunkIndex, p.sentenceCursor);

        const audio = getPlayerEl() || new Audio();
        audio.src = url;
        audio.playbackRate = p.rate;
        p.currentAudio = audio;

        audio.onended = () => {
          if (sid !== p.sessionId || !p.isPlaying) return;
          p.sentenceCursor += 1;
          speakNextSentence(sid);
        };
        audio.onerror = () => {
          if (sid !== p.sessionId || !p.isPlaying) return;
          p.sentenceCursor += 1;
          speakNextSentence(sid);
        };
        await audio.play();
        updateAudioBar();
      } catch (err) {
        if (err.name === "AbortError" || sid !== p.sessionId) return;
        if (err.name === "NotAllowedError") {
          p.isPlaying = false;
          updateAudioBar("వినడానికి ప్లే ▶ బటన్ నొక్కండి");
          return;
        }
        showBanner(`ఆడియో ప్లేబ్యాక్ సమస్య: ${err.message}`);
        stopAudio();
      }
      return;
    }

    // Browser Offline SpeechSynthesis fallback
    if (!("speechSynthesis" in window)) {
      showBanner("ఈ బ్రౌజర్‌లో Offline TTS లేదు. పై కుడి ⚙ సెట్టింగ్‌లలో Gemini API Key ఇవ్వండి.");
      stopAudio();
      return;
    }
    const availableVoices = window.speechSynthesis.getVoices();
    const voice = resolveTtsVoice();
    if (availableVoices.length > 0 && !voice && /[\u0c00-\u0c7f]/.test(sentence)) {
      showBanner(
        "ఈ బ్రౌజర్‌లో తెలుగు వాయిస్ లేదు. సహజ AI తెలుగు వాయిస్ & విశ్లేషణ కోసం పై కుడివైపు ⚙ సెట్టింగ్‌లలో Gemini API Key ఇవ్వండి (లేదా Microsoft Edge బ్రౌజర్ వాడండి)."
      );
      stopAudio();
      return;
    }
    const utt = new SpeechSynthesisUtterance(sentence);
    utt.lang = "te-IN";
    utt.rate = p.rate;
    if (voice) utt.voice = voice;

    utt.onend = () => {
      if (sid !== p.sessionId || !p.isPlaying) return;
      p.sentenceCursor += 1;
      speakNextSentence(sid);
    };
    utt.onerror = () => {
      if (sid !== p.sessionId || !p.isPlaying) return;
      p.sentenceCursor += 1;
      speakNextSentence(sid);
    };
    window.speechSynthesis.speak(utt);
  }

  function togglePlayPause() {
    unlockAudioElement();
    const p = state.playback;
    if (!p.isActive) return;
    if (p.isPlaying) {
      p.isPlaying = false;
      if (useServerNeuralTts() && p.currentAudio) {
        p.currentAudio.pause();
      } else {
        p.sessionId += 1;
        stopCurrentOutputOnly();
      }
      updateAudioBar();
    } else {
      p.isPlaying = true;
      updateAudioBar();
      if (useServerNeuralTts() && p.currentAudio && p.currentAudio.paused && p.currentAudio.src) {
        p.currentAudio.play().catch(() => {
          const sid = ++p.sessionId;
          speakNextSentence(sid);
        });
      } else {
        const sid = ++p.sessionId;
        if (p.sentenceCursor < p.sentences.length) {
          speakNextSentence(sid);
        } else if (p.isBookMode) {
          loadAndPlayChunk(sid, p.chunkIndex);
        }
      }
    }
  }

  async function jumpAudioChunk(delta) {
    unlockAudioElement();
    const p = state.playback;
    if (!p.isBookMode) return;
    const nextIdx = p.chunkIndex + delta;
    if (nextIdx < 0 || nextIdx >= p.totalChunks) return;
    p.sessionId += 1;
    const sid = p.sessionId;
    p.isPlaying = true;
    stopCurrentOutputOnly();
    await loadAndPlayChunk(sid, nextIdx);
  }

  // Upload PDF / TXT
  async function handleFileUpload(file) {
    if (!file) return;
    $("upload-progress").classList.remove("hidden");
    showBanner(`'${file.name}' అప్‌లోడ్ మరియు ఇండెక్సింగ్ జరుగుతోంది...`);

    try {
      let res;
      if (state.standaloneMode) {
        res = await standalone().uploadTxtFile(file);
      } else {
        const form = new FormData();
        form.append("file", file);
        res = await apiJson("/api/books/upload", { method: "POST", body: form });
      }
      showBanner(`'${res.title_te}' విజయవంతంగా ఇండెక్స్ చేయబడింది!`);
      await loadHealthAndBooks();
      await openBookById(res.book_id, 0, false);
    } catch (err) {
      showBanner(`అప్‌లోడ్ విఫలమైంది: ${err.message}`);
    } finally {
      $("upload-progress").classList.add("hidden");
      $("file-upload-input").value = "";
    }
  }

    // Event wiring
    function init() {
      applyTheme(localStorage.getItem(THEME_KEY) || "dark");
      $("theme-toggle-btn")?.addEventListener("click", () => {
        applyTheme(document.body.classList.contains("light") ? "dark" : "light");
      });

      appendMessage({
      isUser: false,
      text: "నమస్కారం! మీ 99 తెలుగు ఆధ్యాత్మిక గ్రంథాలపై ఏ ప్రశ్నైనా టెక్స్ట్ లేదా వాయిస్ ద్వారా అడగండి. సమాధానంతో పాటు ఏ పుస్తకంలో ఉందో రిఫరెన్సులు చూపిస్తాను. ఏదైనా పుస్తకం పేరు చెప్పి 'బిగ్గరగా చదువు' అంటే చదివి వినిపిస్తాను.",
    });

    $("banner-close").addEventListener("click", hideBanner);

    let searchTimer = null;
    $("library-search").addEventListener("input", (e) => {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => searchBooks(e.target.value), 220);
    });

    $("file-upload-input").addEventListener("change", (e) => {
      handleFileUpload(e.target.files?.[0]);
    });

    $("ask-form").addEventListener("submit", (e) => {
      e.preventDefault();
      askQuestion();
    });

    $("question-input").addEventListener("keydown", (e) => {
      if (e.key === "Enter" && !e.shiftKey) {
        e.preventDefault();
        askQuestion();
      }
    });

    document.querySelectorAll("#sample-chips .chip").forEach((chip) => {
      chip.addEventListener("click", () => askQuestion(chip.dataset.q));
    });

    $("mic-btn").addEventListener("click", toggleVoiceInput);

    $("font-dec-btn").addEventListener("click", () => {
      state.fontSizePx = Math.max(14, state.fontSizePx - 2);
      renderReaderChunks();
    });
    $("font-inc-btn").addEventListener("click", () => {
      state.fontSizePx = Math.min(28, state.fontSizePx + 2);
      renderReaderChunks();
    });
    $("listen-book-btn").addEventListener("click", () => {
      if (!state.activeBook) return;
      const start = state.highlightedChunk ?? state.readerChunks[0]?.chunk_index ?? 0;
      startBookAudio(state.activeBook, start);
    });

    // TOC Modal
    $("toc-btn").addEventListener("click", () => {
      const list = $("toc-list");
      list.replaceChildren();
      for (const entry of state.readerToc) {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "toc-item";
        btn.textContent = `${entry.heading || "భాగం"} (భాగం ${entry.start_chunk + 1})`;
        btn.addEventListener("click", () => {
          $("toc-modal").classList.add("hidden");
          openBook(state.activeBook, entry.start_chunk, false);
        });
        list.appendChild(btn);
      }
      $("toc-modal").classList.remove("hidden");
    });
    $("toc-close-btn").addEventListener("click", () => $("toc-modal").classList.add("hidden"));

    // Audio Controls
    $("audio-toggle-btn").addEventListener("click", togglePlayPause);
    $("audio-prev-btn").addEventListener("click", () => jumpAudioChunk(-1));
    $("audio-next-btn").addEventListener("click", () => jumpAudioChunk(1));
    $("audio-stop-btn").addEventListener("click", stopAudio);
    document.querySelectorAll(".speed-pill").forEach((btn) => {
      btn.addEventListener("click", () => {
        const rate = parseFloat(btn.dataset.rate);
        state.playback.rate = rate;
        updateAudioBar();
        if (state.playback.isPlaying) {
          if (useServerNeuralTts() && state.playback.currentAudio) {
            state.playback.currentAudio.playbackRate = rate;
          } else {
            const sid = ++state.playback.sessionId;
            stopCurrentOutputOnly();
            speakNextSentence(sid);
          }
        }
      });
    });

    // Mobile Tabs
    document.querySelectorAll(".nav-btn").forEach((btn) => {
      btn.addEventListener("click", () => switchMobileTab(btn.dataset.target));
    });

    // Settings Modal (option cards + voice pills for full mobile visibility)
    $("engine-btn-server")?.addEventListener("click", () => {
      $("voice-engine-select").value = "server";
      syncVoiceSettingsVisibility();
    });
    $("engine-btn-browser")?.addEventListener("click", () => {
      $("voice-engine-select").value = "browser";
      syncVoiceSettingsVisibility();
    });
    document.querySelectorAll("#gemini-voice-pills .voice-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        $("gemini-voice-select").value = pill.dataset.voice;
        syncVoiceSettingsVisibility();
      });
    });
    $("open-settings-btn").addEventListener("click", () => {
      $("api-url-input").value = state.apiBase;
      $("gemini-key-input").value = state.geminiKey;
      $("voice-engine-select").value = state.voiceEngine;
      $("gemini-voice-select").value = state.geminiVoice;
      syncVoiceSettingsVisibility();
      $("settings-modal").classList.remove("hidden");
    });
    $("settings-close-btn").addEventListener("click", () => $("settings-modal").classList.add("hidden"));
    $("settings-save-btn").addEventListener("click", () => {
      state.apiBase = $("api-url-input").value.trim().replace(/\/+$/, "");
      localStorage.setItem("thraitha_api_base", state.apiBase);
      state.geminiKey = $("gemini-key-input").value.trim();
      localStorage.setItem("thraitha_gemini_api_key", state.geminiKey);
      state.voiceEngine = $("voice-engine-select").value || "server";
      localStorage.setItem("thraitha_voice_engine", state.voiceEngine);
      state.geminiVoice = $("gemini-voice-select").value || "Kore";
      localStorage.setItem("thraitha_gemini_voice", state.geminiVoice);
      state.selectedVoiceUri = $("tts-voice-select").value || "";
      localStorage.setItem("thraitha_voice_uri", state.selectedVoiceUri);
      $("settings-modal").classList.add("hidden");
      loadHealthAndBooks();
    });

    if ("speechSynthesis" in window) {
      populateVoices();
      window.speechSynthesis.onvoiceschanged = populateVoices;
    }

    loadHealthAndBooks();
  }

  document.addEventListener("DOMContentLoaded", init);
})();
