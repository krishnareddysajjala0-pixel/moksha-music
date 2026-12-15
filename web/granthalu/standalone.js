(() => {
  const DB_NAME = "thraitha_granthalu_web";
  const DB_VERSION = 1;
  const DATASET_KEY = "books_99_v2";

  const STOPWORDS = new Set([
    "ఏమిటి", "ఎవరు", "ఎక్కడ", "ఎప్పుడు", "ఎందుకు", "ఎలా", "గురించి", "అంటే",
    "చెప్పు", "చెప్పండి", "తెలుపు", "తెలపండి", "ఉంది", "ఉన్నాయి", "ఉన్నవి", "వివరించు",
    "వివరించండి", "పుస్తకం", "పుస్తకము", "గ్రంథం", "గ్రంథము", "బిగ్గరగా", "చదువు", "వినిపించు",
    "what", "who", "where", "when", "why", "how", "is", "are", "the", "a", "an",
    "in", "of", "to", "for", "and", "or", "about", "tell", "me", "explain",
    "book", "books", "read", "aloud", "loudly", "please", "meaning"
  ]);

  const READ_TRIGGERS = [
    "చదువు", "చదివి", "వినిపించు", "బిగ్గరగా", "ఆడియో",
    "read aloud", "read loudly", "read the book", "read this book", "play book"
  ];

  const QA_MODELS = ["gemini-3.6-flash", "gemini-2.5-flash", "gemini-flash-latest"];
  const TTS_MODELS = ["gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview"];
  const preferredModel = { qa: null, tts: null };

  // Common Romanized Telugu (Tanglish) & English spiritual terms mapped to Telugu script
  const ROMAN_TO_TELUGU = {
    buddi: ["బుద్ధి", "బుద్ది"],
    buddhi: ["బుద్ధి"],
    budhi: ["బుద్ధి"],
    intellect: ["బుద్ధి", "వివేకము"],
    manasu: ["మనస్సు", "మనసు"],
    manassu: ["మనస్సు"],
    mind: ["మనస్సు", "మనసు"],
    chittam: ["చిత్తము", "చిత్తం"],
    chitham: ["చిత్తము"],
    aham: ["అహము", "అహంకారము"],
    ahankaram: ["అహంకారము", "అహము"],
    ego: ["అహంకారము", "అహము"],
    atma: ["ఆత్మ"],
    aatma: ["ఆత్మ"],
    atman: ["ఆత్మ"],
    soul: ["ఆత్మ", "జీవాత్మ"],
    jeevatma: ["జీవాత్మ"],
    jivatma: ["జీవాత్మ"],
    paramatma: ["పరమాత్మ"],
    paramaatma: ["పరమాత్మ"],
    god: ["భగవంతుడు", "దేవుడు", "పరమాత్మ"],
    devudu: ["దేవుడు", "భగవంతుడు"],
    bhagavanthudu: ["భగవంతుడు"],
    karma: ["కర్మ", "కర్మము"],
    karmalu: ["కర్మలు", "కర్మ"],
    gnanam: ["జ్ఞానము", "జ్ఞానం"],
    jnanam: ["జ్ఞానము", "జ్ఞానం"],
    gyanam: ["జ్ఞానము"],
    knowledge: ["జ్ఞానము", "జ్ఞానం"],
    jnani: ["జ్ఞాని"],
    gnani: ["జ్ఞాని"],
    bhakti: ["భక్తి"],
    moksham: ["మోక్షము", "మోక్షం"],
    moksha: ["మోక్షము", "మోక్షం"],
    dhyanam: ["ధ్యానము", "ధ్యానం"],
    meditation: ["ధ్యానము"],
    thraitham: ["త్రైత", "త్రైత సిద్ధాంతము"],
    thraitha: ["త్రైత"],
    siddhantham: ["సిద్ధాంతము"],
    bhagavadgita: ["భగవద్గీత"],
    gita: ["భగవద్గీత", "గీత"],
    geetha: ["భగవద్గీత", "గీత"],
    prabodha: ["ప్రబోధ"],
    subodha: ["సుబోధ"],
    punarjanma: ["పునర్జన్మ"],
    janma: ["జన్మ", "జన్మము"],
    maranam: ["మరణము", "మరణం"],
    shakti: ["శక్తి"],
    sakti: ["శక్తి"],
    maya: ["మాయ"],
    papam: ["పాపము", "పాపం"],
    papa: ["పాపము"],
    punyam: ["పుణ్యము", "పుణ్యం"],
    yagnam: ["యజ్ఞము", "యజ్ఞములు"],
    yajnam: ["యజ్ఞము", "యజ్ఞములు"],
    mantram: ["మంత్రము", "మంత్రం"],
    samsaram: ["సంసారము"],
    pranayamam: ["ప్రాణాయామము"],
    yogam: ["యోగము"],
    yoga: ["యోగము", "యోగం"],
    satyam: ["సత్యము", "సత్యం"],
    dharmam: ["ధర్మము", "ధర్మం"],
    dharma: ["ధర్మము", "ధర్మం"],
    adharmam: ["అధర్మము"],
    guruvu: ["గురువు"],
    guru: ["గురువు"],
    shishyudu: ["శిష్యుడు"],
    sariram: ["శరీరము"],
    shareeram: ["శరీరము"],
    deham: ["దేహము", "శరీరము"],
    body: ["శరీరము", "దేహము"],
    indriyalu: ["ఇంద్రియములు"],
    trigunalu: ["త్రిగుణములు"],
    sattva: ["సత్వ", "సత్వగుణము"],
    rajas: ["రజో", "రజోగుణము"],
    tamas: ["తమో", "తమోగుణము"],
    vedam: ["వేదము", "వేదములు"],
    shanti: ["శాంతి"],
    peace: ["శాంతి"],
    prema: ["ప్రేమ"],
    jeevudu: ["జీవుడు"],
    prapancham: ["ప్రపంచము"],
    sukham: ["సుఖము"],
    dukkham: ["దుఃఖము"]
  };

  const store = {
    ready: false,
    edgeGemini: false,
    edgeSarvam: false,
    loadingPromise: null,
    books: [],
    booksById: new Map(),
    chunksByBook: new Map(),
    tocByBook: new Map(),
    flatChunks: [],
    nextUploadId: 100001,
  };

  function openDb() {
    return new Promise((resolve, reject) => {
      if (!("indexedDB" in window)) {
        reject(new Error("IndexedDB unavailable"));
        return;
      }
      const req = indexedDB.open(DB_NAME, DB_VERSION);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains("dataset")) db.createObjectStore("dataset");
        if (!db.objectStoreNames.contains("uploads")) db.createObjectStore("uploads", { keyPath: "book.id" });
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error || new Error("IndexedDB open error"));
    });
  }

  async function idbGet(storeName, key) {
    try {
      const db = await openDb();
      return await new Promise((resolve) => {
        const tx = db.transaction(storeName, "readonly");
        const req = tx.objectStore(storeName).get(key);
        req.onsuccess = () => resolve(req.result ?? null);
        req.onerror = () => resolve(null);
      });
    } catch {
      return null;
    }
  }

  async function idbPut(storeName, value, key) {
    try {
      const db = await openDb();
      await new Promise((resolve) => {
        const tx = db.transaction(storeName, "readwrite");
        const os = tx.objectStore(storeName);
        if (key !== undefined) os.put(value, key);
        else os.put(value);
        tx.oncomplete = () => resolve();
        tx.onerror = () => resolve();
      });
    } catch {
      // Ignore storage quota / private-browsing failures silently
    }
  }

  async function idbGetAll(storeName) {
    try {
      const db = await openDb();
      return await new Promise((resolve) => {
        const tx = db.transaction(storeName, "readonly");
        const req = tx.objectStore(storeName).getAll();
        req.onsuccess = () => resolve(req.result || []);
        req.onerror = () => resolve([]);
      });
    } catch {
      return [];
    }
  }

  async function decodeJsonBundle(arrayBuffer) {
    const u8 = new Uint8Array(arrayBuffer);
    const isGzip = u8.length >= 2 && u8[0] === 0x1f && u8[1] === 0x8b;
    let jsonText;
    if (isGzip) {
      if (!("DecompressionStream" in window)) {
        throw new Error("ఈ బ్రౌజర్‌లో DecompressionStream సపోర్ట్ లేదు. దయచేసి ఆధునిక Chrome/Edge వాడండి.");
      }
      const stream = new Blob([arrayBuffer]).stream().pipeThrough(new DecompressionStream("gzip"));
      jsonText = await new Response(stream).text();
    } else {
      jsonText = new TextDecoder("utf-8").decode(u8);
    }
    return JSON.parse(jsonText);
  }

  function addBookToMemory(book, rawChunks) {
    store.books.push(book);
    store.booksById.set(book.id, book);
    const list = [];
    const seenHeadings = new Set();
    const toc = [];

    for (let i = 0; i < rawChunks.length; i++) {
      const r = rawChunks[i];
      const ch = Array.isArray(r)
        ? {
            id: book.id * 100000 + r[1],
            book_id: r[0],
            chunk_index: r[1],
            heading: r[2] || "",
            page_label: r[3] || "",
            content: r[4] || "",
          }
        : r;
      list.push(ch);

      const hKey = ch.heading || "";
      if (!seenHeadings.has(hKey)) {
        seenHeadings.add(hKey);
        toc.push({
          start_chunk: ch.chunk_index,
          heading: ch.heading,
          page_label: ch.page_label,
        });
      }

      store.flatChunks.push({
        chunk: ch,
        book,
        lowerContent: ch.content.toLowerCase(),
        lowerMeta: `${book.title_te} ${ch.heading}`.toLowerCase(),
      });
    }
    store.chunksByBook.set(book.id, list);
    store.tocByBook.set(book.id, toc);
  }

  function buildIndex(baseData, uploadedRecords) {
    store.books = [];
    store.booksById.clear();
    store.chunksByBook.clear();
    store.tocByBook.clear();
    store.flatChunks = [];

    const chunksGrouped = new Map();
    for (const row of baseData.chunks || []) {
      const bid = row[0];
      let arr = chunksGrouped.get(bid);
      if (!arr) {
        arr = [];
        chunksGrouped.set(bid, arr);
      }
      arr.push(row);
    }

    for (const b of baseData.books || []) {
      addBookToMemory(b, chunksGrouped.get(b.id) || []);
    }

    let maxUploadId = 100000;
    for (const rec of uploadedRecords || []) {
      if (rec?.book?.id) {
        maxUploadId = Math.max(maxUploadId, rec.book.id);
        addBookToMemory(rec.book, rec.chunks || []);
      }
    }
    store.nextUploadId = maxUploadId + 1;

    store.books.sort((a, b) => {
      const na = a.book_number ?? 999999;
      const nb = b.book_number ?? 999999;
      return na !== nb ? na - nb : a.id - b.id;
    });
    store.ready = true;
  }

  async function ensureReady(onProgress) {
    if (store.ready) return;
    if (store.loadingPromise) return store.loadingPromise;

    store.loadingPromise = (async () => {
      onProgress?.("ఆఫ్‌లైన్ 99 గ్రంథాల డేటా తనిఖీ అవుతోంది...");
      let baseData = await idbGet("dataset", DATASET_KEY);
      if (!baseData || !Array.isArray(baseData.books) || !baseData.books.length) {
        onProgress?.("99 తెలుగు గ్రంథాలు డౌన్‌లోడ్ అవుతున్నాయి (8.7 MB)...");
        const res = await fetch("./granthalu-data.json.gz");
        if (!res.ok) {
          throw new Error(`గ్రంథాల డేటాబేస్ ఫైల్ లోడ్ కాలేదు (HTTP ${res.status})`);
        }
        const buf = await res.arrayBuffer();
        onProgress?.("గ్రంథాల ఇండెక్స్ సిద్ధమవుతోంది...");
        baseData = await decodeJsonBundle(buf);
        await idbPut("dataset", baseData, DATASET_KEY);
      }
      const uploads = await idbGetAll("uploads");
      buildIndex(baseData, uploads);
    })();

    try {
      await store.loadingPromise;
    } finally {
      store.loadingPromise = null;
    }
  }

  async function checkEdgeConfig() {
    try {
      const ctrl = new AbortController();
      const timer = setTimeout(() => ctrl.abort(), 2000);
      const res = await fetch("/api/edge-config", { signal: ctrl.signal });
      clearTimeout(timer);
      if (res.ok) {
        const data = await res.json().catch(() => ({}));
        store.edgeGemini = Boolean(data?.edge_gemini);
        store.edgeSarvam = Boolean(data?.edge_sarvam);
        return store.edgeGemini || store.edgeSarvam;
      }
    } catch {
      // ignore on pure static/local servers
    }
    store.edgeGemini = false;
    store.edgeSarvam = false;
    return false;
  }

  function hasEdgeGemini() {
    return store.edgeGemini;
  }

  function hasEdgeSarvam() {
    return store.edgeSarvam;
  }

  function isAiReady(apiKey, sarvamKey = "") {
    return Boolean((apiKey && apiKey.trim()) || (sarvamKey && sarvamKey.trim()) || store.edgeGemini || store.edgeSarvam);
  }

  function cleanTerms(query) {
    const matches = (query || "").match(/[\u0c00-\u0c7fa-zA-Z0-9]+/g) || [];
    const seen = new Set();
    const out = [];
    const addTerm = (t) => {
      const low = (t || "").toLowerCase();
      if (!low || seen.has(low)) return;
      seen.add(low);
      out.push(low);
    };

    for (const token of matches) {
      if (token.length < 2) continue;
      const low = token.toLowerCase();
      if (STOPWORDS.has(low)) continue;
      const mapped = ROMAN_TO_TELUGU[low];
      if (mapped) {
        for (const te of mapped) addTerm(te);
      }
      addTerm(low);
      if (out.length >= 14) break;
    }
    return out;
  }

  function listBooks(query = "") {
    const q = (query || "").trim().toLowerCase();
    if (!q) return [...store.books];
    return store.books.filter(
      (b) => b.title_te.toLowerCase().includes(q) || (b.filename || "").toLowerCase().includes(q)
    );
  }

  function getBook(bookId) {
    const book = store.booksById.get(bookId);
    if (!book) throw new Error("పుస్తకం కనుగొనబడలేదు");
    return { book, toc: store.tocByBook.get(bookId) || [] };
  }

  function getBookChunks(bookId, offset = 0, limit = 30) {
    const book = store.booksById.get(bookId);
    if (!book) throw new Error("పుస్తకం కనుగొనబడలేదు");
    const all = store.chunksByBook.get(bookId) || [];
    return {
      book_id: bookId,
      book_title: book.title_te,
      total_chunks: book.total_chunks,
      offset,
      chunks: all.slice(offset, offset + limit),
    };
  }

  function detectReadBookIntent(question) {
    const qLow = (question || "").toLowerCase();
    if (!READ_TRIGGERS.some((t) => qLow.includes(t))) return null;

    const terms = cleanTerms(question);
    const numMatch = question.match(/\b(\d{1,3})\b/);
    const reqNum = numMatch ? parseInt(numMatch[1], 10) : null;

    let bestBook = null;
    let bestScore = 0;

    for (const b of store.books) {
      const titleLow = b.title_te.toLowerCase();
      let score = 0;
      if (reqNum !== null && b.book_number === reqNum) score += 20;
      for (const term of terms) {
        if (titleLow.includes(term)) score += term.length >= 4 ? 10 : 5;
      }
      if (score > bestScore) {
        bestScore = score;
        bestBook = b;
      }
    }

    if (bestBook && bestScore >= 5) return bestBook;
    return null;
  }

  function makeExcerpt(text, maxLen = 220) {
    const clean = (text || "").replace(/\s+/g, " ").trim();
    return clean.length <= maxLen ? clean : clean.slice(0, maxLen - 1).trimEnd() + "…";
  }

  function searchChunks(terms, expandedTerms = [], topK = 12) {
    const primary = terms.filter(Boolean);
    const extra = expandedTerms.filter((t) => t && !primary.includes(t));
    if (!primary.length && !extra.length) return [];

    const phrase = primary.length >= 2 ? primary.slice(0, 4).join(" ") : "";
    const scored = [];

    for (const entry of store.flatChunks) {
      let score = 0;
      let distinctHits = 0;
      const { lowerContent, lowerMeta } = entry;

      for (const t of primary) {
        let idx = lowerContent.indexOf(t);
        if (idx !== -1) {
          distinctHits += 1;
          let count = 1;
          while (count < 4) {
            idx = lowerContent.indexOf(t, idx + t.length);
            if (idx === -1) break;
            count += 1;
          }
          score += count * 3.0;
        }
        if (lowerMeta.includes(t)) {
          if (idx === -1) distinctHits += 1;
          score += 4.5;
        }
      }

      if (distinctHits === 0 && extra.length) {
        for (const t of extra) {
          if (lowerContent.includes(t)) {
            score += 1.6;
            distinctHits += 0.5;
          } else if (lowerMeta.includes(t)) {
            score += 2.2;
            distinctHits += 0.5;
          }
        }
      } else if (score > 0 && extra.length) {
        for (const t of extra) {
          if (lowerContent.includes(t)) score += 1.2;
        }
      }

      if (score <= 0) continue;
      if (phrase && lowerContent.includes(phrase)) score += 10.0;
      score += distinctHits * 4.5;

      scored.push({ entry, score });
    }

    scored.sort((a, b) => b.score - a.score);

    const perBook = new Map();
    const picked = [];
    for (const item of scored) {
      const bid = item.entry.book.id;
      const cnt = perBook.get(bid) || 0;
      if (cnt >= 3) continue;
      perBook.set(bid, cnt + 1);
      picked.push(item.entry);
      if (picked.length >= topK) break;
    }
    return picked;
  }

  async function callGeminiJson(modelList, apiKey, payload, scope = "qa") {
    const cleanKey = (apiKey || "").trim();
    if (!cleanKey && store.edgeGemini) {
      const res = await fetch("/api/edge-gemini", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ scope, payload }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data?.detail || `HTTP ${res.status}`);
      }
      return data;
    }

    const cached = preferredModel[scope];
    const ordered = cached ? [cached, ...modelList.filter((m) => m !== cached)] : modelList;
    let lastErr = null;
    for (const model of ordered) {
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(cleanKey)}`;
      try {
        const res = await fetch(url, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
          const msg = data?.error?.message || `HTTP ${res.status}`;
          lastErr = new Error(msg);
          if ([404, 429, 500, 503].includes(res.status)) continue;
          throw lastErr;
        }
        preferredModel[scope] = model;
        return data;
      } catch (err) {
        lastErr = err;
        if (err.name === "TypeError") throw err;
      }
    }
    throw lastErr || new Error("Gemini API అభ్యర్థన విఫలమైంది");
  }

  function extractGeminiText(resp) {
    const parts = resp?.candidates?.[0]?.content?.parts || [];
    return parts.map((p) => p.text || "").join("").trim();
  }

  async function expandSearchTerms(question, apiKey) {
    if (!isAiReady(apiKey)) return [];
    try {
      const resp = await callGeminiJson(QA_MODELS, apiKey, {
        contents: [
          {
            parts: [
              {
                text:
                  "For this spiritual/devotional question (could be English, Romanized Telugu/Tanglish, or Telugu script) about Thraitha Siddhantham Telugu books, " +
                  "give 5 to 8 relevant Telugu script keywords or synonyms (comma-separated Telugu words only, no explanation):\n" +
                  `Question: ${question}`,
              },
            ],
          },
        ],
      });
      const raw = extractGeminiText(resp);
      return cleanTerms(raw).slice(0, 8);
    } catch {
      return [];
    }
  }

  const FOLLOWUP_MARKERS = [
    "ఉదాహరణ", "సరళంగా", "ఇంకా", "వివరంగా", "దీనికి", "దానికి",
    "దీని", "దాని", "అది", "ఇది", "example", "simple", "more", "explain", "detail"
  ];

  async function getDailyWisdom() {
    await ensureReady();
    const candidates = store.flatChunks.filter((e) => {
      const len = (e.chunk.content || "").length;
      return len >= 180 && len <= 900;
    });
    const pool = candidates.length ? candidates : store.flatChunks;
    if (!pool.length) return null;
    const now = new Date();
    const iso = now.toISOString().slice(0, 10);
    const seed = parseInt(iso.replace(/-/g, ""), 10) || 20260101;
    const picked = pool[seed % pool.length];
    return {
      date: iso,
      book_id: picked.book.id,
      book_number: picked.book.book_number,
      book_title: picked.book.title_te,
      chunk_index: picked.chunk.chunk_index,
      heading: picked.chunk.heading,
      page_label: picked.chunk.page_label,
      quote: makeExcerpt(picked.chunk.content, 260),
    };
  }

  function parseJsonLoose(raw) {
    let cleaned = String(raw || "").trim();
    if (cleaned.startsWith("```")) {
      cleaned = cleaned.replace(/^```(?:json)?\s*/i, "").replace(/\s*```$/, "");
    }
    try {
      return JSON.parse(cleaned);
    } catch {
      const m = cleaned.match(/\{[\s\S]*\}/);
      if (m) return JSON.parse(m[0]);
      throw new Error("Invalid JSON from AI");
    }
  }

  async function callSarvamChat(prompt, sarvamKey) {
    const cleanKey = (sarvamKey || "").trim();
    const payload = {
      model: "sarvam-105b",
      temperature: 0.2,
      max_tokens: 1400,
      response_format: { type: "json_object" },
      messages: [
        {
          role: "system",
          content:
            "మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై నిపుణుడైన AI గురువు. యూజర్ ఇచ్చిన [REF N] భాగాలను మాత్రమే ఆధారం చేసుకుని పూర్తి, స్పష్టమైన తెలుగు సమాధానాన్ని JSON ఆబ్జెక్ట్‌గా మాత్రమే ఇవ్వండి. JSON కీలు: answer_telugu (పూర్తి వివరణాత్మక తెలుగు సమాధానం), spoken_reply (markdown లేకుండా సహజ తెలుగు వాక్యాలు), selected_refs (integer ref_index మరియు ఆ భాగంలోని అసలు తెలుగు quote ఉన్న జాబితా).",
        },
        { role: "user", content: prompt },
      ],
    };

    let res;
    if (!cleanKey && store.edgeSarvam) {
      res = await fetch("/api/edge-sarvam-chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ payload }),
      });
    } else {
      res = await fetch("https://api.sarvam.ai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "api-subscription-key": cleanKey,
        },
        body: JSON.stringify(payload),
      });
    }
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data?.detail || data?.error?.message || `Sarvam HTTP ${res.status}`);
    const content = data?.choices?.[0]?.message?.content || "";
    return parseJsonLoose(content);
  }

  async function askQuestion(question, apiKey = "", topK = 12, history = [], sarvamKey = "", aiProvider = "auto") {
    await ensureReady();
    const readBook = detectReadBookIntent(question);
    if (readBook) {
      const msg = `'${readBook.title_te}' పుస్తకాన్ని మొదటి నుండి బిగ్గరగా చదివి వినిపిస్తున్నాను.`;
      return {
        answer_telugu: msg,
        spoken_reply: msg,
        intent: "read_book",
        read_book_id: readBook.id,
        read_book_title: readBook.title_te,
        read_start_chunk: 0,
        references: [],
        used_gemini: false,
        search_terms: [],
      };
    }

    const safeHist = Array.isArray(history)
      ? history.filter((h) => h && h.text).slice(-4)
      : [];
    const baseTerms = cleanTerms(question);
    let searchQuery = question;
    if (safeHist.length) {
      const qLow = (question || "").toLowerCase();
      const isFollowup = baseTerms.length <= 3 || FOLLOWUP_MARKERS.some((m) => qLow.includes(m));
      if (isFollowup) {
        const prevUser = safeHist
          .filter((h) => h.role === "user")
          .map((h) => String(h.text).slice(0, 120))
          .join(" ")
          .slice(-180);
        if (prevUser) searchQuery = `${prevUser} ${question}`.trim();
      }
    }

    const cleanGem = (apiKey || "").trim();
    const cleanSar = (sarvamKey || "").trim();
    const prov = (aiProvider || "auto").toLowerCase();
    const canSarvam = Boolean(cleanSar || store.edgeSarvam) && (prov === "auto" || prov === "sarvam");
    const canGemini = Boolean(cleanGem || store.edgeGemini) && (prov === "auto" || prov === "gemini");
    const hasTelugu = /[\u0c00-\u0c7f]/.test(searchQuery);

    const terms = cleanTerms(searchQuery);
    const expanded = canGemini && !(canSarvam && hasTelugu) ? await expandSearchTerms(searchQuery, cleanGem) : [];
    const picked = searchChunks(terms, expanded, topK);
    const highlightTerms = [...new Set([...baseTerms, ...terms, ...expanded])].slice(0, 8);

    if (!picked.length) {
      const msg = "మీ ప్రశ్నకు సరిపడే అంశాలు ఈ గ్రంథాలలో కనబడలేదు. దయచేసి తెలుగు పదాలతో (లేదా స్పష్టమైన ఇంగ్లీష్ పదాలతో) ప్రయత్నించండి.";
      return {
        answer_telugu: msg,
        spoken_reply: msg,
        intent: "qa",
        references: [],
        used_gemini: false,
        search_terms: highlightTerms,
      };
    }

    const toRef = (entry, quote) => ({
      book_id: entry.book.id,
      book_number: entry.book.book_number,
      book_title: entry.book.title_te,
      chunk_index: entry.chunk.chunk_index,
      heading: entry.chunk.heading,
      page_label: entry.chunk.page_label,
      excerpt: quote || makeExcerpt(entry.chunk.content),
    });

    const contextBlob = picked
      .map((e, idx) => {
        const loc = [e.book.title_te, e.chunk.heading, e.chunk.page_label].filter(Boolean).join(" | ");
        return `[REF ${idx}] (${loc})\n${e.chunk.content}`;
      })
      .join("\n\n---\n\n");

    const histBlock = safeHist.length
      ? "మునుపటి సంభాషణ:\n" +
        safeHist
          .map((h) => `${h.role === "user" ? "యూజర్" : "AI"}: ${String(h.text).slice(0, 260)}`)
          .join("\n") +
        "\n\n"
      : "";

    const prompt =
      "మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై లోతైన అవగాహన ఉన్న సహాయక AI గురువు.\n" +
      "నియమాలు:\n" +
      "1. కేవలం క్రింద ఇచ్చిన [REF N] గ్రంథ భాగాల ఆధారంగానే ఖచ్చితమైన, స్పష్టమైన తెలుగు సమాధానం (answer_telugu) ఇవ్వండి.\n" +
      "2. బయటి ఊహలు కలపకండి. సమాధానం ఈ గ్రంథాలలో లేకపోతే లేదని నిజాయితీగా చెప్పండి.\n" +
      "3. spoken_reply లో markdown (*, #, బ్రాకెట్లు, [REF 0]) లేకుండా సహజమైన తెలుగు వాక్యాలు ఇవ్వండి.\n" +
      "4. selected_refs లో సమాధానానికి ఆధారమైన REF సంఖ్యలను (ref_index) మరియు ఆ భాగంలోని చిన్న తెలుగు వాక్యాన్ని (quote) ఇవ్వండి.\n" +
      "5. మునుపటి సంభాషణ ఉంటే దానికి అనుగుణంగా కొనసాగింపు సమాధానం ఇవ్వండి.\n\n" +
      `${histBlock}ప్రశ్న: ${question}\n\nగ్రంథ భాగాలు:\n${contextBlob}`;

    const formatParsed = (parsed) => {
      const seen = new Set();
      const refsOut = [];
      for (const pick of parsed.selected_refs || []) {
        const entry = picked[pick.ref_index];
        if (!entry) continue;
        const k = `${entry.book.id}:${entry.chunk.chunk_index}`;
        if (seen.has(k)) continue;
        seen.add(k);
        refsOut.push(toRef(entry, String(pick.quote || "").trim()));
      }
      return {
        answer_telugu: String(parsed.answer_telugu || "").trim(),
        spoken_reply: String(parsed.spoken_reply || parsed.answer_telugu || "").trim(),
        intent: "qa",
        references: refsOut.length ? refsOut : picked.slice(0, 5).map((e) => toRef(e)),
        used_gemini: true,
        search_terms: highlightTerms,
      };
    };

    if (canSarvam) {
      try {
        const parsed = await callSarvamChat(prompt, cleanSar);
        const out = formatParsed(parsed);
        if (out.answer_telugu && out.answer_telugu.length >= 12 && out.answer_telugu.replace(/[.…\s]/g, "")) return out;
      } catch (err) {
        if (!canGemini) {
          const refsOut = picked.slice(0, 6).map((e) => toRef(e));
          const body = refsOut.slice(0, 3).map((r, i) => `[${i + 1}] ${r.book_title}: ${r.excerpt}`).join("\n\n");
          return {
            answer_telugu: `(Sarvam AI సమస్య: ${err.message} — గ్రంథ శోధన ఫలితాలు క్రింద ఉన్నాయి)\n\n${body}`,
            spoken_reply: `${refsOut[0].book_title} గ్రంథంలో ఉన్న భాగం: ${refsOut[0].excerpt}`,
            intent: "qa",
            references: refsOut,
            used_gemini: false,
            search_terms: highlightTerms,
          };
        }
      }
    }

    if (canGemini) {
      try {
        const resp = await callGeminiJson(QA_MODELS, cleanGem, {
          contents: [{ parts: [{ text: prompt }] }],
          generationConfig: {
            temperature: 0.2,
            responseMimeType: "application/json",
            responseSchema: {
              type: "OBJECT",
              properties: {
                answer_telugu: { type: "STRING" },
                spoken_reply: { type: "STRING" },
                selected_refs: {
                  type: "ARRAY",
                  items: {
                    type: "OBJECT",
                    properties: {
                      ref_index: { type: "INTEGER" },
                      quote: { type: "STRING" },
                    },
                    required: ["ref_index", "quote"],
                  },
                },
              },
              required: ["answer_telugu", "spoken_reply", "selected_refs"],
            },
          },
        });
        return formatParsed(JSON.parse(extractGeminiText(resp)));
      } catch (err) {
        const refsOut = picked.slice(0, 6).map((e) => toRef(e));
        const body = refsOut.slice(0, 3).map((r, i) => `[${i + 1}] ${r.book_title}: ${r.excerpt}`).join("\n\n");
        return {
          answer_telugu: `(Gemini AI సమస్య: ${err.message} — గ్రంథ శోధన ఫలితాలు క్రింద ఉన్నాయి)\n\n${body}`,
          spoken_reply: `${refsOut[0].book_title} గ్రంథంలో ఉన్న భాగం: ${refsOut[0].excerpt}`,
          intent: "qa",
          references: refsOut,
          used_gemini: false,
          search_terms: highlightTerms,
        };
      }
    }

    const refsOut = picked.slice(0, 6).map((e) => toRef(e));
    const lines = refsOut
      .slice(0, 4)
      .map((r, i) => `[${i + 1}] ${r.book_title}${r.heading ? ` (${r.heading})` : ""}: ${r.excerpt}`);
    return {
      answer_telugu:
        "గ్రంథాలలో దొరికిన ముఖ్య భాగాలు (పూర్తి AI విశ్లేషణ కోసం ⚙ సెట్టింగ్‌లలో Sarvam AI Key లేదా Gemini API Key ఇవ్వండి):\n\n" +
        lines.join("\n\n"),
      spoken_reply: `${refsOut[0].book_title} పుస్తకంలో ఈ విధంగా ఉంది. ${refsOut[0].excerpt}`,
      intent: "qa",
      references: refsOut,
      used_gemini: false,
      search_terms: highlightTerms,
    };
  }

  function pcmToWavBlob(b64Data, mimeType) {
    const binStr = atob(b64Data);
    const len = binStr.length;
    const raw = new Uint8Array(len);
    for (let i = 0; i < len; i++) raw[i] = binStr.charCodeAt(i);

    if (len >= 4 && raw[0] === 0x52 && raw[1] === 0x49 && raw[2] === 0x46 && raw[3] === 0x46) {
      return new Blob([raw], { type: "audio/wav" });
    }
    const rateMatch = (mimeType || "").match(/rate=(\d+)/);
    const rate = rateMatch ? parseInt(rateMatch[1], 10) : 24000;
    const wav = new ArrayBuffer(44 + len);
    const v = new DataView(wav);
    const wStr = (off, s) => {
      for (let i = 0; i < s.length; i++) v.setUint8(off + i, s.charCodeAt(i));
    };
    wStr(0, "RIFF");
    v.setUint32(4, 36 + len, true);
    wStr(8, "WAVE");
    wStr(12, "fmt ");
    v.setUint32(16, 16, true);
    v.setUint16(20, 1, true);
    v.setUint16(22, 1, true);
    v.setUint32(24, rate, true);
    v.setUint32(28, rate * 2, true);
    v.setUint16(32, 2, true);
    v.setUint16(34, 16, true);
    wStr(36, "data");
    v.setUint32(40, len, true);
    new Uint8Array(wav, 44).set(raw);
    return new Blob([wav], { type: "audio/wav" });
  }

  async function synthesizeSpeech(text, voiceName, apiKey) {
    if (!isAiReady(apiKey)) throw new Error("Gemini API Key ఇవ్వలేదు");
    const clean = (text || "").replace(/[*#_`]+/g, " ").replace(/\[REF\s*\d+]/g, "").trim().slice(0, 1200);
    if (!clean) throw new Error("ఖాళీ టెక్స్ట్");

    const cleanKey = (apiKey || "").trim();
    if (!cleanKey && store.edgeGemini) {
      const res = await fetch("/api/edge-tts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: clean, voice_name: voiceName || "Kore" }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err?.detail || `HTTP ${res.status}`);
      }
      return await res.blob();
    }

    const resp = await callGeminiJson(TTS_MODELS, cleanKey, {
      contents: [{ parts: [{ text: clean }] }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          voiceConfig: {
            prebuiltVoiceConfig: { voiceName: voiceName || "Kore" },
          },
        },
      },
    }, "tts");
    const parts = resp?.candidates?.[0]?.content?.parts || [];
    for (const part of parts) {
      const inline = part.inlineData;
      if (inline?.data) {
        return pcmToWavBlob(inline.data, inline.mimeType || "audio/wav");
      }
    }
    throw new Error("Gemini TTS ఆడియో రాలేదు");
  }

  async function uploadTxtFile(file) {
    await ensureReady();
    const ext = (file.name.split(".").pop() || "").toLowerCase();
    if (!["txt", "md"].includes(ext)) {
      throw new Error("సర్వర్ లేని Web ఆఫ్‌లైన్ మోడ్‌లో .txt / .md ఫైల్స్ మాత్రమే అప్‌లోడ్ చేయగలరు. PDF కోసం Android యాప్ లేదా Python సర్వర్ వాడండి.");
    }
    const text = (await file.text()).replace(/\r\n/g, "\n").trim();
    if (text.length < 20) throw new Error("ఫైల్‌లో చదవదగిన టెక్స్ట్ తక్కువగా ఉంది.");

    const baseName = file.name.replace(/\.[^.]+$/, "");
    const numMatch = baseName.match(/^(\d+)[_\s.-]+(.+)$/);
    const bookNumber = numMatch ? parseInt(numMatch[1], 10) : null;
    const title = (numMatch ? numMatch[2] : baseName).replace(/_/g, " ").trim() || baseName;

    const paragraphs = text.split(/\n{2,}/).map((p) => p.trim()).filter(Boolean);
    const chunks = [];
    let buf = "";
    let idx = 0;
    const bookId = store.nextUploadId++;

    for (const para of paragraphs) {
      if (buf && buf.length + para.length + 2 > 1200) {
        chunks.push([bookId, idx++, "", "", buf]);
        buf = para;
      } else {
        buf = buf ? `${buf}\n\n${para}` : para;
      }
    }
    if (buf) chunks.push([bookId, idx++, "", "", buf]);

    const book = {
      id: bookId,
      book_number: bookNumber,
      title_te: title,
      filename: file.name,
      total_chunks: chunks.length,
      total_chars: text.length,
      source_type: ext,
    };
    await idbPut("uploads", { book, chunks });
    addBookToMemory(book, chunks);
    store.books.sort((a, b) => (a.book_number ?? 999999) - (b.book_number ?? 999999) || a.id - b.id);
    return { book_id: book.id, title_te: book.title_te, total_chunks: book.total_chunks };
  }

  async function transcribeAudio(blob, apiKey, sarvamKey = "") {
    const cleanSar = (sarvamKey || "").trim();
    if (cleanSar || store.edgeSarvam) {
      try {
        const form = new FormData();
        form.append("file", blob, "question.webm");
        form.append("model", "saaras:v3");
        form.append("mode", "transcribe");
        form.append("language_code", "te-IN");
        const res = !cleanSar && store.edgeSarvam
          ? await fetch("/api/edge-sarvam-stt", { method: "POST", body: form })
          : await fetch("https://api.sarvam.ai/speech-to-text", {
              method: "POST",
              headers: { "api-subscription-key": cleanSar },
              body: form,
            });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data?.transcript) return String(data.transcript).trim();
        if (!isAiReady(apiKey)) throw new Error(data?.detail || data?.error?.message || `Sarvam STT HTTP ${res.status}`);
      } catch (err) {
        if (!isAiReady(apiKey)) throw err;
      }
    }
    if (!isAiReady(apiKey)) {
      throw new Error("ఈ బ్రౌజర్‌లో లైవ్ వాయిస్ టైపింగ్ అందుబాటులో లేదు. ⚙ సెట్టింగ్‌లలో Sarvam AI Key లేదా Gemini API Key ఇవ్వండి.");
    }
    const buf = await blob.arrayBuffer();
    const bytes = new Uint8Array(buf);
    let bin = "";
    for (let i = 0; i < bytes.length; i += 0x8000) {
      bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
    }
    const b64 = btoa(bin);
    const resp = await callGeminiJson(QA_MODELS, apiKey, {
      contents: [
        {
          parts: [
            { inlineData: { mimeType: blob.type || "audio/webm", data: b64 } },
            {
              text:
                "Listen to this spoken Telugu spiritual/devotional question and transcribe it accurately " +
                "in clean UTF-8 Telugu script. Return only the transcribed Telugu text without commentary.",
            },
          ],
        },
      ],
    }, "qa");
    return extractGeminiText(resp);
  }

  function base64ToBlob(b64Data, mimeType = "audio/wav") {
    const binStr = atob(b64Data);
    const len = binStr.length;
    const raw = new Uint8Array(len);
    for (let i = 0; i < len; i++) raw[i] = binStr.charCodeAt(i);
    return new Blob([raw], { type: mimeType });
  }

  async function synthesizeSarvamSpeech(text, speaker, sarvamKey) {
    const cleanKey = (sarvamKey || "").trim();
    const clean = (text || "").replace(/[*#_`]+/g, " ").replace(/\[REF\s*\d+]/g, "").trim().slice(0, 2400);
    if (!clean) throw new Error("ఖాళీ టెక్స్ట్");

    if (!cleanKey && store.edgeSarvam) {
      const res = await fetch("/api/edge-sarvam-tts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: clean, voice_name: speaker || "tarun_te_narration" }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err?.detail || `Sarvam Edge HTTP ${res.status}`);
      }
      return await res.blob();
    }
    if (!cleanKey) throw new Error("Sarvam AI కోసం సెట్టింగ్‌లలో Sarvam API Key ఇవ్వండి.");

    const url = "https://api.sarvam.ai/text-to-speech";
    const headers = {
      "Content-Type": "application/json",
      "api-subscription-key": cleanKey,
    };
    const safeSpeaker = (speaker || "tarun_te_narration").toLowerCase();
    const modelName = ["shubh", "priya", "ishita"].includes(safeSpeaker) ? "bulbul:v3" : "bulbul:v4-flash";
    const payload = {
      text: clean,
      language_code: "te-IN",
      model: modelName,
      speaker: safeSpeaker,
      output_audio_codec: "mp3",
      enable_cached_responses: true,
    };

    const res = await fetch(url, { method: "POST", headers, body: JSON.stringify(payload) });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data?.error?.message || `Sarvam AI HTTP ${res.status}`);
    }
    const b64 = data?.audios?.[0];
    if (!b64) throw new Error("Sarvam AI ఆడియో రాలేదు");
    return base64ToBlob(b64, "audio/mpeg");
  }

  window.GranthaluStandalone = {
    ensureReady,
    checkEdgeConfig,
    hasEdgeGemini,
    hasEdgeSarvam,
    isAiReady,
    listBooks,
    getBook,
    getBookChunks,
    getDailyWisdom,
    cleanTerms,
    askQuestion,
    synthesizeSpeech,
    synthesizeSarvamSpeech,
    transcribeAudio,
    uploadTxtFile,
    getStats: () => ({ booksCount: store.books.length, chunksCount: store.flatChunks.length }),
  };
})();
