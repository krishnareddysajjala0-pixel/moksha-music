(() => {
  const urlParams = new URLSearchParams(window.location.search);
  const urlParamBase = urlParams.get("apiBase");
  const isEmbedded = urlParams.get("embedded") === "1";
  const openBookParam = urlParams.get("openBook");
  const openChunkParam = parseInt(urlParams.get("chunk") || "0", 10) || 0;
  const autoPlayParam = urlParams.get("play") === "1";
  const state = {
    apiBase: (urlParamBase || "").trim().replace(/\/+$/, ""),
    books: [],
    activeBook: null,
    readerChunks: [],
    readerToc: [],
    highlightedChunk: null,
    fontSizePx: parseInt(localStorage.getItem("thraitha_font_size_px") || "18", 10) || 18,
    fontFamily: localStorage.getItem("thraitha_font_family") || "sans",
    libraryMode: "all",
    chatHistory: [],
    lastSearchTerms: [],
    dailyWisdom: null,
    isAsking: false,
    isListening: false,
    // Audio playback state
    playback: {
      isActive: false,
      isPlaying: false,
      isBookMode: false,
      bookId: null,
      bookTitle: "",
      bookTotalChars: 0,
      chunkIndex: 0,
      totalChunks: 0,
      isSeeking: false,
      rate: 1.0,
      sentences: [],
      sentenceCursor: 0,
      loadedMap: new Map(),
      sessionId: 0,
      currentAudio: null,
      audioUrlCache: new Map(),
      abortCtrl: null,
    },
    voiceEngine: localStorage.getItem("thraitha_voice_engine") || "sarvam",
    aiProvider: localStorage.getItem("thraitha_ai_provider") || "auto",
    edgeVoice: localStorage.getItem("thraitha_edge_voice") || "te-IN-MohanNeural",
    sarvamKey: (localStorage.getItem("thraitha_sarvam_api_key") || "").trim(),
    sarvamVoice: localStorage.getItem("thraitha_sarvam_voice") || "tarun_te_narration",
    geminiVoice: localStorage.getItem("thraitha_gemini_voice") || "Kore",
    geminiKey: (localStorage.getItem("thraitha_gemini_api_key") || "").trim(),
    selectedVoiceUri: localStorage.getItem("thraitha_voice_uri") || "",
    standaloneMode: false,
  };

  function standalone() {
    return window.GranthaluStandalone;
  }

  function features() {
    return window.GranthaluFeatures;
  }

  function useServerNeuralTts() {
    if (state.voiceEngine === "edge") return !state.standaloneMode;
    if (state.voiceEngine === "sarvam") return Boolean(state.sarvamKey || !state.standaloneMode);
    return state.voiceEngine === "server" && (!state.standaloneMode || standalone()?.isAiReady(state.geminiKey));
  }

  function activeVoiceName() {
    if (state.voiceEngine === "edge") return state.edgeVoice;
    if (state.voiceEngine === "sarvam") return state.sarvamVoice;
    return state.geminiVoice;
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
        const aiModes = [];
        if (health.sarvam_configured || state.sarvamKey) aiModes.push("Sarvam AI");
        if (health.gemini_configured || state.geminiKey) aiModes.push("Gemini AI");
        const aiMode = aiModes.length ? `${aiModes.join(" + ")} సిద్ధం` : "కీవర్డ్ సెర్చ్ మోడ్";
        $("status-subtitle").textContent = `${health.books_count} గ్రంథాలు • ${aiMode}`;
        state.books = booksRes.books || [];
        renderBooksList();
        renderContinueReading();
        loadDailyWisdom();
        handleDeepLinkIfPending();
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
      if (standalone().hasEdgeSarvam() || state.sarvamKey) modeLabel = "Sarvam AI సిద్ధం";
      else if (standalone().hasEdgeGemini()) modeLabel = "Gemini Cloud AI సిద్ధం";
      else if (state.geminiKey) modeLabel = "Web Gemini AI సిద్ధం";
      $("status-subtitle").textContent = `${stats.booksCount} గ్రంథాలు • ${modeLabel}`;
      renderBooksList();
      renderContinueReading();
      loadDailyWisdom();
      handleDeepLinkIfPending();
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

  let deepLinkHandled = false;
  function handleDeepLinkIfPending() {
    if (deepLinkHandled || !openBookParam) return;
    deepLinkHandled = true;
    const bid = parseInt(openBookParam, 10);
    if (!Number.isNaN(bid) && bid > 0) {
      openBookById(bid, openChunkParam, autoPlayParam);
    }
  }

  function updateBookmarkBadge() {
    const bms = features()?.loadBookmarks() || [];
    const el = $("bm-count-badge");
    if (el) el.textContent = String(bms.length);
  }

  function renderContinueReading() {
    const card = $("continue-read-card");
    if (!card) return;
    const last = features()?.getLastRead();
    if (!last || !last.bookId) {
      card.classList.add("hidden");
      return;
    }
    card.replaceChildren();
    const info = document.createElement("div");
    const kicker = document.createElement("div");
    kicker.className = "resume-kicker";
    kicker.textContent = "📖 చివరిగా చదివిన చోటు";
    const title = document.createElement("div");
    title.className = "resume-title";
    title.textContent = last.bookTitle || "గ్రంథం";
    const meta = document.createElement("div");
    meta.className = "resume-meta";
    meta.textContent = `భాగం ${(last.chunkIndex || 0) + 1}${last.totalChunks ? ` / ${last.totalChunks}` : ""}`;
    info.append(kicker, title, meta);

    const arrow = document.createElement("span");
    arrow.className = "mini-pill primary";
    arrow.textContent = "కొనసాగించు →";

    card.append(info, arrow);
    card.onclick = () => openBookById(last.bookId, last.chunkIndex || 0, false);
    card.classList.remove("hidden");
  }

  async function loadDailyWisdom() {
    const cached = features()?.getCachedDailyWisdom();
    if (cached && cached.quote) {
      state.dailyWisdom = cached;
      renderDailyWisdom();
      return;
    }
    try {
      let item = null;
      if (state.standaloneMode) {
        item = await standalone()?.getDailyWisdom();
      } else {
        item = await apiJson("/api/daily-wisdom");
      }
      if (item && item.quote) {
        state.dailyWisdom = item;
        features()?.saveDailyWisdom(item);
        renderDailyWisdom();
      }
    } catch {
      // silent
    }
  }

  function renderDailyWisdom() {
    const card = $("daily-wisdom-card");
    const d = state.dailyWisdom;
    if (!card || !d || !d.quote) return;
    const prefix = d.book_number != null ? `${d.book_number}) ` : "";
    $("daily-source").textContent = `${prefix}${d.book_title}`;
    $("daily-quote").textContent = d.quote;
    card.classList.remove("hidden");
  }

  // Telugu TTS reading duration estimator (~12.5 chars/sec measured on gemini-3.8-flash-lite-tts)
  const TELUGU_CHARS_PER_SEC = 12.5;

  function estimateBookSeconds(book, rate = 1.0) {
    if (!book) return 0;
    const chars = book.total_chars || (book.total_chunks || 0) * 900;
    return Math.max(10, Math.round(chars / TELUGU_CHARS_PER_SEC / Math.max(0.5, rate || 1.0)));
  }

  function formatDurationTe(totalSec) {
    const s = Math.max(0, Math.round(totalSec));
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    if (h > 0) return m > 0 ? `~${h}గం ${m}నిమి` : `~${h}గం`;
    if (m > 0) return `~${m} నిమి`;
    return `~${Math.max(1, s)} సె`;
  }

  function formatClock(totalSec) {
    const s = Math.max(0, Math.floor(totalSec));
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const sec = s % 60;
    if (h > 0) return `${h}:${String(m).padStart(2, "0")}:${String(sec).padStart(2, "0")}`;
    return `${m}:${String(sec).padStart(2, "0")}`;
  }

  function currentBookTotalSec() {
    const p = state.playback;
    const chars = p.bookTotalChars || (p.totalChunks || 1) * 900;
    return Math.max(10, Math.round(chars / TELUGU_CHARS_PER_SEC / Math.max(0.5, p.rate || 1.0)));
  }

  function currentBookProgressFraction() {
    const p = state.playback;
    if (!p.isBookMode || !p.totalChunks) return 0;
    let inChunk = 0;
    if (p.sentences.length > 0) {
      let sentFrac = 0;
      const el = p.currentAudio;
      if (el && Number.isFinite(el.duration) && el.duration > 0) {
        sentFrac = Math.min(1, el.currentTime / el.duration);
      }
      inChunk = Math.min(1, (p.sentenceCursor + sentFrac) / p.sentences.length);
    }
    return Math.max(0, Math.min(1, (p.chunkIndex + inChunk) / p.totalChunks));
  }

  function updateSeekSliderUi() {
    const p = state.playback;
    const row = $("audio-seek-row");
    const slider = $("audio-seek");
    const curEl = $("audio-cur-time");
    const totEl = $("audio-tot-time");
    if (!row || !slider || !curEl || !totEl) return;

    row.classList.toggle("hidden", !p.isBookMode);
    if (!p.isBookMode || p.isSeeking) return;

    const totalSec = currentBookTotalSec();
    const frac = currentBookProgressFraction();
    const curSec = Math.round(frac * totalSec);
    slider.value = String(Math.round(frac * 1000));
    const pct = Math.round(frac * 1000) / 10;
    slider.style.background = `linear-gradient(90deg, var(--primary) 0%, var(--primary) ${pct}%, var(--border) ${pct}%)`;
    curEl.textContent = formatClock(curSec);
    totEl.textContent = formatClock(totalSec);
  }

  function renderBooksList() {
    updateBookmarkBadge();
    const container = $("books-list");
    container.replaceChildren();

    if (state.libraryMode === "bookmarks") {
      const q = ($("library-search").value || "").trim().toLowerCase();
      const bms = (features()?.loadBookmarks() || []).filter(
        (b) =>
          !q ||
          (b.bookTitle || "").toLowerCase().includes(q) ||
          (b.excerpt || "").toLowerCase().includes(q) ||
          (b.note || "").toLowerCase().includes(q)
      );
      if (!bms.length) {
        const empty = document.createElement("p");
        empty.className = "helper-text";
        empty.textContent = "ఇంకా బుక్‌మార్క్‌లు ఏవీ సేవ్ చేయలేదు. పుస్తక పఠనంలో ఏదైనా భాగంపై ⭐ నొక్కండి.";
        container.appendChild(empty);
        return;
      }
      const frag = document.createDocumentFragment();
      for (const bm of bms) {
        const card = document.createElement("div");
        card.className = "bookmark-card";

        const title = document.createElement("div");
        title.className = "bm-title";
        const prefix = bm.bookNumber != null ? `${bm.bookNumber}) ` : "";
        title.textContent = `${prefix}${bm.bookTitle} • భాగం ${(bm.chunkIndex || 0) + 1}`;
        title.addEventListener("click", () => openBookById(bm.bookId, bm.chunkIndex || 0, false));

        const exc = document.createElement("div");
        exc.className = "bm-excerpt";
        exc.textContent = bm.excerpt || "";
        exc.addEventListener("click", () => openBookById(bm.bookId, bm.chunkIndex || 0, false));

        card.append(title, exc);
        if (bm.note) {
          const noteEl = document.createElement("div");
          noteEl.className = "bm-note";
          noteEl.textContent = `📝 ${bm.note}`;
          card.appendChild(noteEl);
        }

        const acts = document.createElement("div");
        acts.className = "bm-actions";
        const openBtn = document.createElement("button");
        openBtn.type = "button";
        openBtn.className = "mini-pill primary";
        openBtn.textContent = "చదవండి";
        openBtn.addEventListener("click", () => openBookById(bm.bookId, bm.chunkIndex || 0, false));

        const noteBtn = document.createElement("button");
        noteBtn.type = "button";
        noteBtn.className = "mini-pill";
        noteBtn.textContent = bm.note ? "నోట్ మార్చు" : "+ నోట్";
        noteBtn.addEventListener("click", () => {
          const next = window.prompt("మీ వ్యక్తిగత నోట్:", bm.note || "");
          if (next !== null) {
            features()?.updateBookmarkNote(bm.bookId, bm.chunkIndex, next);
            renderBooksList();
          }
        });

        const delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "mini-pill";
        delBtn.textContent = "తొలగించు";
        delBtn.addEventListener("click", () => {
          features()?.toggleBookmark({ bookId: bm.bookId, chunkIndex: bm.chunkIndex });
          renderBooksList();
          renderReaderChunks();
        });

        acts.append(openBtn, noteBtn, delBtn);
        card.appendChild(acts);
        frag.appendChild(card);
      }
      container.appendChild(frag);
      return;
    }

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
      const estLabel = formatDurationTe(estimateBookSeconds(book, state.playback.rate || 1));
      meta.textContent = `${book.total_chunks} భాగాలు • ${estLabel}`;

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
  function appendMessage({ isUser, text, spokenReply = "", references = [], highlightTerms = [] }) {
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
      const shareBtn = document.createElement("button");
      shareBtn.type = "button";
      shareBtn.className = "share-btn";
      shareBtn.textContent = "📤 షేర్";
      shareBtn.addEventListener("click", async () => {
        const res = await features()?.shareText({ title: "త్రైత గ్రంథాలయ AI", text });
        if (res === "copied") showBanner("సమాధానం కాపీ అయింది — WhatsApp లో పేస్ట్ చేయవచ్చు!");
      });
      actions.append(speakBtn, shareBtn);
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
        if (features() && highlightTerms.length) {
          features().renderHighlightedText(exc, ref.excerpt, highlightTerms);
        } else {
          exc.textContent = ref.excerpt;
        }
        refCard.appendChild(exc);

        wrap.appendChild(refCard);
      }
    }

    list.appendChild(wrap);
    list.scrollTop = list.scrollHeight;
  }

    // Sync 2-mode Theme (dark / light) with Moksha Music
    const THEME_KEY = "moksha_music_theme_v1";
    function applyTheme(mode) {
      const normalized = mode === "light" ? "light" : "dark";
      document.body.classList.toggle("light", normalized === "light");
      const btn = $("theme-toggle-btn");
      if (btn) {
        btn.textContent = normalized === "dark" ? "☀️" : "🌙";
        btn.title = normalized === "dark" ? "లైట్ మోడ్‌కు మార్చు" : "డార్క్ మోడ్‌కు మార్చు";
      }
      localStorage.setItem(THEME_KEY, normalized);
    }

    function applyFontFamily(fam) {
      const isSerif = fam === "serif";
      state.fontFamily = isSerif ? "serif" : "sans";
      document.body.classList.toggle("font-serif", isSerif);
      const btn = $("font-family-btn");
      if (btn) {
        btn.style.fontFamily = isSerif ? "'Noto Serif Telugu', serif" : "'Noto Sans Telugu', sans-serif";
        btn.title = isSerif ? "సాధారణ ఫాంట్ (Sans) కు మార్చు" : "గ్రంథ శైలి ఫాంట్ (Serif) కు మార్చు";
      }
      localStorage.setItem("thraitha_font_family", state.fontFamily);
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
      const histToSend = state.chatHistory.slice(-4);
      const askHeaders = { "Content-Type": "application/json" };
      if (state.sarvamKey) askHeaders["X-Sarvam-Key"] = state.sarvamKey;
      const res = state.standaloneMode
        ? await standalone().askQuestion(q, state.geminiKey, 12, histToSend, state.sarvamKey, state.aiProvider)
        : await apiJson("/api/ask", {
            method: "POST",
            headers: askHeaders,
            body: JSON.stringify({
              question: q,
              top_k: 12,
              history: histToSend,
              ai_provider: state.aiProvider || "auto",
            }),
          });
      typing.remove();

      const fallbackTerms = standalone()?.cleanTerms ? standalone().cleanTerms(q) : q.split(/\s+/).filter((w) => w.length >= 2);
      const hlTerms = Array.isArray(res.search_terms) && res.search_terms.length ? res.search_terms : fallbackTerms;
      state.lastSearchTerms = hlTerms;

      state.chatHistory.push({ role: "user", text: q });
      if (res.answer_telugu) state.chatHistory.push({ role: "assistant", text: res.answer_telugu.slice(0, 260) });
      if (state.chatHistory.length > 8) state.chatHistory = state.chatHistory.slice(-8);

      appendMessage({
        isUser: false,
        text: res.answer_telugu,
        spokenReply: res.spoken_reply,
        references: res.references || [],
        highlightTerms: hlTerms,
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
    const estRead = formatDurationTe(estimateBookSeconds(book, state.playback.rate || 1));
    $("reader-meta").textContent = `మొత్తం ${book.total_chunks} భాగాలు • వినడానికి ${estRead}`;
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
      features()?.saveLastRead({
        bookId: book.id,
        bookNumber: book.book_number,
        bookTitle: book.title_te,
        chunkIndex: targetChunk,
        totalChunks: book.total_chunks,
      });
      renderContinueReading();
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

      const actions = document.createElement("div");
      actions.className = "chunk-actions";

      const isBm = Boolean(features()?.isBookmarked(state.activeBook.id, ch.chunk_index));
      const bmBtn = document.createElement("button");
      bmBtn.type = "button";
      bmBtn.className = "bm-btn" + (isBm ? " active" : "");
      bmBtn.title = isBm ? "బుక్‌మార్క్ తొలగించు" : "బుక్‌మార్క్ సేవ్ చేయి";
      bmBtn.textContent = isBm ? "★" : "☆";
      bmBtn.addEventListener("click", () => {
        const added = features()?.toggleBookmark({
          bookId: state.activeBook.id,
          bookNumber: state.activeBook.book_number,
          bookTitle: state.activeBook.title_te,
          chunkIndex: ch.chunk_index,
          heading: ch.heading,
          excerpt: ch.content,
        });
        bmBtn.classList.toggle("active", Boolean(added));
        bmBtn.textContent = added ? "★" : "☆";
        updateBookmarkBadge();
        showBanner(added ? "⭐ బుక్‌మార్క్ సేవ్ అయింది!" : "బుక్‌మార్క్ తొలగించబడింది.");
      });

      const shareBtn = document.createElement("button");
      shareBtn.type = "button";
      shareBtn.className = "bm-btn";
      shareBtn.title = "ఈ భాగాన్ని షేర్ చేయండి";
      shareBtn.textContent = "📤";
      shareBtn.addEventListener("click", async () => {
        const shareBody = `📖 ${state.activeBook.title_te} (భాగం ${ch.chunk_index + 1})\n\n${ch.content.slice(0, 500)}`;
        const r = await features()?.shareText({ title: state.activeBook.title_te, text: shareBody });
        if (r === "copied") showBanner("ఈ భాగం కాపీ అయింది!");
      });

      const playBtn = document.createElement("button");
      playBtn.type = "button";
      playBtn.className = "chunk-play-btn";
      playBtn.textContent = "▶ ఇక్కడి నుండి";
      playBtn.addEventListener("click", () => startBookAudio(state.activeBook, ch.chunk_index));

      actions.append(bmBtn, shareBtn, playBtn);
      top.append(label, actions);

      const body = document.createElement("div");
      body.className = "chunk-body";
      body.style.fontSize = `${state.fontSizePx}px`;
      if (features() && state.lastSearchTerms.length) {
        features().renderHighlightedText(body, ch.content, state.lastSearchTerms);
      } else {
        body.textContent = ch.content;
      }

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
            const text = await standalone().transcribeAudio(blob, state.geminiKey, state.sarvamKey);
            res = { text };
          } else {
            const form = new FormData();
            form.append("audio", blob, "question.webm");
            const sttHeaders = state.sarvamKey ? { "X-Sarvam-Key": state.sarvamKey } : {};
            res = await apiJson("/api/stt", { method: "POST", headers: sttHeaders, body: form });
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

  // Telugu TTS & Book Read-Aloud (Edge Neural / Sarvam AI Bulbul / Gemini Neural / Browser fallback)
  function syncVoiceSettingsVisibility() {
    const engine = $("voice-engine-select").value || "edge";
    $("engine-btn-edge")?.classList.toggle("active", engine === "edge");
    $("engine-btn-sarvam")?.classList.toggle("active", engine === "sarvam");
    $("engine-btn-server")?.classList.toggle("active", engine === "server");
    $("engine-btn-browser")?.classList.toggle("active", engine === "browser");

    const edgeVoice = $("edge-voice-select")?.value || "te-IN-MohanNeural";
    document.querySelectorAll("#edge-voice-pills .voice-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.voice === edgeVoice);
    });
    const sarvamVoice = $("sarvam-voice-select")?.value || "tarun_te_narration";
    document.querySelectorAll("#sarvam-voice-pills .voice-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.voice === sarvamVoice);
    });
    const chosenVoice = $("gemini-voice-select").value || "Kore";
    document.querySelectorAll("#gemini-voice-pills .voice-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.voice === chosenVoice);
    });

    const aiProv = $("ai-provider-select")?.value || "auto";
    document.querySelectorAll("#ai-provider-pills .voice-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.provider === aiProv);
    });
    $("edge-voice-wrap")?.classList.toggle("hidden", engine !== "edge");
    $("sarvam-voice-wrap")?.classList.toggle("hidden", engine !== "sarvam");
    $("gemini-voice-wrap").classList.toggle("hidden", engine !== "server");
    $("browser-voice-wrap").classList.toggle("hidden", engine !== "browser");

    if (engine === "edge") {
      $("tts-note").textContent = state.standaloneMode
        ? "Edge Neural ఉచిత వాయిస్ Python లోకల్ సర్వర్‌తో పనిచేస్తుంది. Online (Cloudflare) లో Sarvam AI, Gemini, లేదా Microsoft Edge బ్రౌజర్ 'పరికర వాయిస్' ఎంచుకోండి."
        : "ఉచిత & వేగవంతమైన Microsoft Edge Neural (Mohan / Shruti) — ఎలాంటి API Key అవసరం లేదు (~1.7s).";
    } else if (engine === "sarvam") {
      $("tts-note").textContent = state.standaloneMode
        ? "Sarvam AI (Bulbul v4 Flash) — Online లో పైన Sarvam API Key ఇవ్వండి (~1.2s అసలు తెలుగు స్వరం)."
        : "Sarvam AI (Bulbul v4 Flash) లోకల్ సర్వర్‌తో సిద్ధంగా ఉంది (~1.2s అసలు తెలుగు స్వరం — Key ఖాళీగా ఉంచవచ్చు).";
    } else if (engine === "server") {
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
    const firstLimit = neural ? 65 : 140;
    const maxLen = neural ? 420 : 280;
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
    const totalEstLabel = p.isBookMode ? ` • మొత్తం ${formatDurationTe(currentBookTotalSec())}` : "";
    $("audio-sub").textContent =
      loadingNote ||
      (p.isBookMode ? `భాగం ${p.chunkIndex + 1} / ${p.totalChunks}${totalEstLabel}` : "AI సమాధానం వినిపిస్తోంది");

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
    $("sleep-timer-btn")?.classList.toggle("hidden", !p.isBookMode);
    updateSeekSliderUi();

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
      el.ontimeupdate = null;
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
    const eng = state.voiceEngine || "edge";
    const voice = activeVoiceName();
    const key = `${state.standaloneMode ? "direct" : "srv"}::${eng}::${voice}::${text}`;
    const cache = state.playback.audioUrlCache;
    if (cache.has(key)) {
      return cache.get(key);
    }
    const fetchAndCacheBlob = async () => {
      const idbBlob = await features()?.getCachedAudioBlob(key);
      if (idbBlob && idbBlob.size > 0) {
        return URL.createObjectURL(idbBlob);
      }
      let blob;
      if (state.standaloneMode) {
        if (eng === "sarvam") {
          blob = await standalone().synthesizeSarvamSpeech(text, voice, state.sarvamKey);
        } else {
          blob = await standalone().synthesizeSpeech(text, voice, state.geminiKey);
        }
      } else {
        const headers = { "Content-Type": "application/json" };
        if (eng === "sarvam" && state.sarvamKey) {
          headers["X-Sarvam-Key"] = state.sarvamKey;
        }
        const res = await fetch(apiUrl("/api/tts"), {
          method: "POST",
          headers,
          body: JSON.stringify({
            text,
            voice_name: voice,
            engine: eng === "server" ? "gemini" : eng,
          }),
          signal,
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.detail || `HTTP ${res.status}`);
        }
        blob = await res.blob();
      }
      features()?.putCachedAudioBlob(key, blob);
      return URL.createObjectURL(blob);
    };
    const promise = fetchAndCacheBlob().catch((err) => {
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
      bookTotalChars: book.total_chars || (book.total_chunks || 0) * 900,
      chunkIndex: Math.max(0, startChunk),
      totalChunks: book.total_chunks,
      isSeeking: false,
      sentences: [],
      sentenceCursor: 0,
    });
    updateAudioBar();
    await loadAndPlayChunk(sid, state.playback.chunkIndex);
  }

  function prefetchUpcomingAudio(chunkIdx, sentenceCursor) {
    if (!useServerNeuralTts()) return;
    const p = state.playback;
    for (let look = 1; look <= 3; look++) {
      if (sentenceCursor + look < p.sentences.length) {
        getServerAudioUrl(p.sentences[sentenceCursor + look]).catch(() => {});
      }
    }
    const nextChunk = p.loadedMap.get(chunkIdx + 1);
    if (nextChunk && sentenceCursor >= Math.max(0, p.sentences.length - 3)) {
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

    features()?.saveLastRead({
      bookId: p.bookId,
      bookTitle: p.bookTitle,
      chunkIndex: chunkIdx,
      totalChunks: p.totalChunks,
    });
    renderContinueReading();

    updateAudioBar();
    // Start TTS synthesis IMMEDIATELY instead of waiting for reader DOM fetch/render
    speakNextSentence(sid);

    if (state.activeBook?.id === p.bookId) {
      const hasInView = state.readerChunks.some((c) => c.chunk_index === chunkIdx);
      if (!hasInView) {
        openBookById(p.bookId, chunkIdx, false).catch(() => {});
      } else {
        renderReaderChunks();
      }
    }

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
      if (features()?.consumeChunkEndSleep()) {
        stopAudio();
        showBanner("🌙 ఈ భాగం పూర్తయింది — స్లీప్ టైమర్ ఆడియోను ఆపివేసింది.");
        return;
      }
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
      let waitTimer = null;
      try {
        const waitStart = Date.now();
        updateAudioBar("తెలుగు వాయిస్ తయారవుతోంది...");
        waitTimer = setInterval(() => {
          if (sid !== p.sessionId || !p.isPlaying) {
            clearInterval(waitTimer);
            return;
          }
          const sec = Math.floor((Date.now() - waitStart) / 1000);
          if (sec >= 1) updateAudioBar(`తెలుగు వాయిస్ తయారవుతోంది (${sec}s)...`);
        }, 1000);
        p.abortCtrl = new AbortController();
        // Fire prefetch of clips +1/+2/+3 in parallel right away so playback never stalls
        prefetchUpcomingAudio(p.chunkIndex, p.sentenceCursor);
        const url = await getServerAudioUrl(sentence, p.abortCtrl.signal);
        clearInterval(waitTimer);
        if (sid !== p.sessionId || !p.isPlaying) return;

        const audio = getPlayerEl() || new Audio();
        audio.src = url;
        audio.playbackRate = p.rate;
        p.currentAudio = audio;

        audio.ontimeupdate = () => {
          if (sid === p.sessionId && p.isBookMode) updateSeekSliderUi();
        };
        audio.onended = () => {
          if (sid !== p.sessionId || !p.isPlaying) return;
          p.sentenceCursor += 1;
          updateSeekSliderUi();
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
        clearInterval(waitTimer);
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
      applyFontFamily(state.fontFamily);
      $("theme-toggle-btn")?.addEventListener("click", () => {
        applyTheme(document.body.classList.contains("light") ? "dark" : "light");
      });

      if (isEmbedded) {
        const backBtn = $("back-to-music-btn");
        if (backBtn) {
          backBtn.classList.remove("hidden");
          backBtn.addEventListener("click", () => {
            window.parent?.postMessage({ type: "moksha-close-granthalu" }, "*");
          });
        }
      }

      if (!isEmbedded && "serviceWorker" in navigator && window.location.protocol.startsWith("http")) {
        navigator.serviceWorker.register("/sw.js").catch(() => {});
      }

      appendMessage({
        isUser: false,
        text: "నమస్కారం! మీ 99 తెలుగు ఆధ్యాత్మిక గ్రంథాలపై ఏ ప్రశ్నైనా టెక్స్ట్ లేదా వాయిస్ ద్వారా అడగండి. సమాధానంతో పాటు ఏ పుస్తకంలో ఉందో రిఫరెన్సులు చూపిస్తాను. ఏదైనా పుస్తకం పేరు చెప్పి 'బిగ్గరగా చదువు' అంటే చదివి వినిపిస్తాను.",
      });

      $("clear-chat-btn")?.addEventListener("click", () => {
        state.chatHistory = [];
        state.lastSearchTerms = [];
        $("chat-messages").replaceChildren();
        appendMessage({
          isUser: false,
          text: "కొత్త సంభాషణ మొదలైంది. మీ తదుపరి ఆధ్యాత్మిక ప్రశ్న అడగండి!",
        });
      });

      // Library Filter Pills
      $("lib-filter-all")?.addEventListener("click", () => {
        state.libraryMode = "all";
        $("lib-filter-all").classList.add("active");
        $("lib-filter-bookmarks").classList.remove("active");
        renderBooksList();
      });
      $("lib-filter-bookmarks")?.addEventListener("click", () => {
        state.libraryMode = "bookmarks";
        $("lib-filter-bookmarks").classList.add("active");
        $("lib-filter-all").classList.remove("active");
        renderBooksList();
      });

      // Daily Wisdom Actions
      $("daily-listen-btn")?.addEventListener("click", () => {
        if (state.dailyWisdom?.quote) speakReply(state.dailyWisdom.quote);
      });
      $("daily-read-btn")?.addEventListener("click", () => {
        if (state.dailyWisdom?.book_id != null) {
          openBookById(state.dailyWisdom.book_id, state.dailyWisdom.chunk_index || 0, false);
        }
      });
      $("daily-share-btn")?.addEventListener("click", async () => {
        if (!state.dailyWisdom?.quote) return;
        const txt = `✨ నేటి జ్ఞాన వాక్యం (${state.dailyWisdom.book_title}):\n\n"${state.dailyWisdom.quote}"`;
        const r = await features()?.shareText({ title: "నేటి జ్ఞాన వాక్యం", text: txt });
        if (r === "copied") showBanner("జ్ఞాన వాక్యం కాపీ అయింది!");
      });

      // Topic Cards
      document.querySelectorAll("#topic-cards .topic-pill").forEach((btn) => {
        btn.addEventListener("click", () => askQuestion(btn.dataset.q));
      });

      // Reader Font Family toggle
      $("font-family-btn")?.addEventListener("click", () => {
        applyFontFamily(state.fontFamily === "serif" ? "sans" : "serif");
      });

      // Tanpura ambient drone & Sleep Timer
      $("tanpura-btn")?.addEventListener("click", () => {
        const active = Boolean(features()?.toggleTanpura());
        $("tanpura-btn").classList.toggle("active", active);
        showBanner(active ? "🕉 ప్రశాంత తాన్‌పురా శ్రుతి ఆన్‌లో ఉంది." : "తాన్‌పురా శ్రుతి ఆపబడింది.");
      });
      $("sleep-timer-btn")?.addEventListener("click", () => $("sleep-modal").classList.remove("hidden"));
      $("sleep-close-btn")?.addEventListener("click", () => $("sleep-modal").classList.add("hidden"));
      document.querySelectorAll("#sleep-modal .sleep-opt").forEach((btn) => {
        btn.addEventListener("click", () => {
          const val = btn.dataset.sleep;
          $("sleep-modal").classList.add("hidden");
          features()?.startSleepTimer(
            val,
            (label) => {
              const badge = $("sleep-badge");
              if (badge) badge.textContent = label || "టైమర్";
              $("sleep-timer-btn")?.classList.toggle("active", Boolean(label));
            },
            () => {
              stopAudio();
              showBanner("🌙 స్లీప్ టైమర్ పూర్తయింది — పఠనం ఆపబడింది.");
            }
          );
        });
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
      localStorage.setItem("thraitha_font_size_px", String(state.fontSizePx));
      renderReaderChunks();
    });
    $("font-inc-btn").addEventListener("click", () => {
      state.fontSizePx = Math.min(28, state.fontSizePx + 2);
      localStorage.setItem("thraitha_font_size_px", String(state.fontSizePx));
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

    // Audio Controls & Book Time Seek Slider
    $("audio-toggle-btn").addEventListener("click", togglePlayPause);
    $("audio-prev-btn").addEventListener("click", () => jumpAudioChunk(-1));
    $("audio-next-btn").addEventListener("click", () => jumpAudioChunk(1));
    $("audio-stop-btn").addEventListener("click", stopAudio);

    const audioSeek = $("audio-seek");
    if (audioSeek) {
      audioSeek.addEventListener("input", () => {
        const p = state.playback;
        if (!p.isBookMode || !p.totalChunks) return;
        p.isSeeking = true;
        const frac = Math.max(0, Math.min(1, parseInt(audioSeek.value, 10) / 1000));
        const totalSec = currentBookTotalSec();
        const targetSec = Math.round(frac * totalSec);
        const targetChunk = Math.min(p.totalChunks - 1, Math.floor(frac * p.totalChunks));
        const pct = Math.round(frac * 1000) / 10;
        audioSeek.style.background = `linear-gradient(90deg, var(--primary) 0%, var(--primary) ${pct}%, var(--border) ${pct}%)`;
        $("audio-cur-time").textContent = formatClock(targetSec);
        $("audio-sub").textContent = `${formatClock(targetSec)} • భాగం ${targetChunk + 1} / ${p.totalChunks} కు వెళ్ళండి`;
      });
      audioSeek.addEventListener("change", async () => {
        unlockAudioElement();
        const p = state.playback;
        p.isSeeking = false;
        if (!p.isBookMode || !p.totalChunks) return;
        const frac = Math.max(0, Math.min(1, parseInt(audioSeek.value, 10) / 1000));
        const targetChunk = Math.min(p.totalChunks - 1, Math.floor(frac * p.totalChunks));
        p.sessionId += 1;
        const sid = p.sessionId;
        p.isPlaying = true;
        stopCurrentOutputOnly();
        await loadAndPlayChunk(sid, targetChunk);
      });
    }

    document.querySelectorAll(".speed-pill").forEach((btn) => {
      btn.addEventListener("click", () => {
        const rate = parseFloat(btn.dataset.rate);
        state.playback.rate = rate;
        updateAudioBar();
        if (state.activeBook) {
          const estRead = formatDurationTe(estimateBookSeconds(state.activeBook, rate));
          $("reader-meta").textContent = `మొత్తం ${state.activeBook.total_chunks} భాగాలు • వినడానికి ${estRead}`;
        }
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
    ["edge", "sarvam", "server", "browser"].forEach((eng) => {
      $(`engine-btn-${eng}`)?.addEventListener("click", () => {
        $("voice-engine-select").value = eng;
        syncVoiceSettingsVisibility();
      });
    });
    document.querySelectorAll("#ai-provider-pills .voice-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        $("ai-provider-select").value = pill.dataset.provider;
        syncVoiceSettingsVisibility();
      });
    });
    document.querySelectorAll("#edge-voice-pills .voice-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        $("edge-voice-select").value = pill.dataset.voice;
        syncVoiceSettingsVisibility();
      });
    });
    document.querySelectorAll("#sarvam-voice-pills .voice-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        $("sarvam-voice-select").value = pill.dataset.voice;
        syncVoiceSettingsVisibility();
      });
    });
    document.querySelectorAll("#gemini-voice-pills .voice-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        $("gemini-voice-select").value = pill.dataset.voice;
        syncVoiceSettingsVisibility();
      });
    });
    $("open-settings-btn").addEventListener("click", () => {
      $("gemini-key-input").value = state.geminiKey;
      $("sarvam-key-input").value = state.sarvamKey;
      $("ai-provider-select").value = state.aiProvider;
      $("voice-engine-select").value = state.voiceEngine;
      $("edge-voice-select").value = state.edgeVoice;
      $("sarvam-voice-select").value = state.sarvamVoice;
      $("gemini-voice-select").value = state.geminiVoice;
      syncVoiceSettingsVisibility();
      $("settings-modal").classList.remove("hidden");
    });
    $("settings-close-btn").addEventListener("click", () => $("settings-modal").classList.add("hidden"));
    $("settings-save-btn").addEventListener("click", () => {
      state.geminiKey = $("gemini-key-input").value.trim();
      localStorage.setItem("thraitha_gemini_api_key", state.geminiKey);
      state.sarvamKey = $("sarvam-key-input").value.trim();
      localStorage.setItem("thraitha_sarvam_api_key", state.sarvamKey);
      state.aiProvider = $("ai-provider-select").value || "auto";
      localStorage.setItem("thraitha_ai_provider", state.aiProvider);
      state.voiceEngine = $("voice-engine-select").value || "sarvam";
      localStorage.setItem("thraitha_voice_engine", state.voiceEngine);
      state.edgeVoice = $("edge-voice-select").value || "te-IN-MohanNeural";
      localStorage.setItem("thraitha_edge_voice", state.edgeVoice);
      state.sarvamVoice = $("sarvam-voice-select").value || "tarun_te_narration";
      localStorage.setItem("thraitha_sarvam_voice", state.sarvamVoice);
      state.geminiVoice = $("gemini-voice-select").value || "Kore";
      localStorage.setItem("thraitha_gemini_voice", state.geminiVoice);
      state.selectedVoiceUri = $("tts-voice-select").value || "";
      localStorage.setItem("thraitha_voice_uri", state.selectedVoiceUri);
      $("settings-modal").classList.add("hidden");
      state.playback.audioUrlCache.clear();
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
