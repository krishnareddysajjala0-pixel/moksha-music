(() => {
  const BOOKMARKS_KEY = "thraitha_bookmarks_v1";
  const LAST_READ_KEY = "thraitha_last_read_v1";
  const DAILY_WISDOM_KEY = "thraitha_daily_wisdom_v1";
  const AUDIO_DB_NAME = "thraitha_tts_cache_v1";
  const AUDIO_STORE = "clips";
  const MAX_AUDIO_CLIPS = 60;

  // --- Bookmarks ---
  function loadBookmarks() {
    try {
      const list = JSON.parse(localStorage.getItem(BOOKMARKS_KEY) || "[]");
      return Array.isArray(list) ? list : [];
    } catch {
      return [];
    }
  }

  function saveBookmarks(list) {
    try {
      localStorage.setItem(BOOKMARKS_KEY, JSON.stringify(list));
    } catch {
      // ignore quota issues
    }
  }

  function isBookmarked(bookId, chunkIndex) {
    return loadBookmarks().some((b) => b.bookId === bookId && b.chunkIndex === chunkIndex);
  }

  function toggleBookmark(entry) {
    const list = loadBookmarks();
    const idx = list.findIndex((b) => b.bookId === entry.bookId && b.chunkIndex === entry.chunkIndex);
    if (idx >= 0) {
      list.splice(idx, 1);
      saveBookmarks(list);
      return false;
    }
    list.unshift({
      bookId: entry.bookId,
      bookNumber: entry.bookNumber ?? null,
      bookTitle: entry.bookTitle || "",
      chunkIndex: entry.chunkIndex,
      heading: entry.heading || "",
      excerpt: (entry.excerpt || "").slice(0, 220),
      note: entry.note || "",
      savedAt: Date.now(),
    });
    saveBookmarks(list);
    return true;
  }

  function updateBookmarkNote(bookId, chunkIndex, note) {
    const list = loadBookmarks();
    const item = list.find((b) => b.bookId === bookId && b.chunkIndex === chunkIndex);
    if (item) {
      item.note = (note || "").trim();
      saveBookmarks(list);
    }
  }

  // --- Continue Reading ---
  function saveLastRead(info) {
    try {
      localStorage.setItem(
        LAST_READ_KEY,
        JSON.stringify({
          bookId: info.bookId,
          bookNumber: info.bookNumber ?? null,
          bookTitle: info.bookTitle,
          chunkIndex: info.chunkIndex,
          totalChunks: info.totalChunks,
          updatedAt: Date.now(),
        })
      );
    } catch {
      // ignore
    }
  }

  function getLastRead() {
    try {
      const parsed = JSON.parse(localStorage.getItem(LAST_READ_KEY) || "null");
      return parsed && parsed.bookId ? parsed : null;
    } catch {
      return null;
    }
  }

  // --- Daily Wisdom Caching ---
  function saveDailyWisdom(item) {
    try {
      localStorage.setItem(DAILY_WISDOM_KEY, JSON.stringify(item));
    } catch {
      // ignore
    }
  }

  function getCachedDailyWisdom() {
    try {
      const today = new Date().toISOString().slice(0, 10);
      const parsed = JSON.parse(localStorage.getItem(DAILY_WISDOM_KEY) || "null");
      return parsed && parsed.date === today ? parsed : null;
    } catch {
      return null;
    }
  }

  // --- Persistent IndexedDB TTS Audio Cache ---
  function openAudioDb() {
    return new Promise((resolve, reject) => {
      if (!("indexedDB" in window)) {
        reject(new Error("IndexedDB unavailable"));
        return;
      }
      const req = indexedDB.open(AUDIO_DB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(AUDIO_STORE)) {
          db.createObjectStore(AUDIO_STORE, { keyPath: "key" });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }

  async function getCachedAudioBlob(key) {
    try {
      const db = await openAudioDb();
      return await new Promise((resolve) => {
        const tx = db.transaction(AUDIO_STORE, "readonly");
        const req = tx.objectStore(AUDIO_STORE).get(key);
        req.onsuccess = () => resolve(req.result?.blob || null);
        req.onerror = () => resolve(null);
      });
    } catch {
      return null;
    }
  }

  async function putCachedAudioBlob(key, blob) {
    if (!blob || blob.size === 0) return;
    try {
      const db = await openAudioDb();
      await new Promise((resolve) => {
        const tx = db.transaction(AUDIO_STORE, "readwrite");
        const os = tx.objectStore(AUDIO_STORE);
        os.put({ key, blob, ts: Date.now() });
        const allReq = os.getAll();
        allReq.onsuccess = () => {
          const items = allReq.result || [];
          if (items.length > MAX_AUDIO_CLIPS) {
            items.sort((a, b) => (a.ts || 0) - (b.ts || 0));
            const removeCount = items.length - MAX_AUDIO_CLIPS;
            for (let i = 0; i < removeCount; i++) {
              os.delete(items[i].key);
            }
          }
        };
        tx.oncomplete = () => resolve();
        tx.onerror = () => resolve();
      });
    } catch {
      // ignore storage quota errors
    }
  }

  // --- Sleep Timer ---
  const sleep = {
    mode: "off", // "off" | "chunk_end" | "minutes"
    endsAt: 0,
    intervalId: null,
    onTick: null,
    onExpire: null,
  };

  function formatRemaining(ms) {
    const totalSec = Math.max(0, Math.ceil(ms / 1000));
    const m = Math.floor(totalSec / 60);
    const s = totalSec % 60;
    return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  }

  function clearSleepTimer() {
    if (sleep.intervalId) {
      clearInterval(sleep.intervalId);
      sleep.intervalId = null;
    }
    sleep.mode = "off";
    sleep.endsAt = 0;
    sleep.onTick?.("");
  }

  function startSleepTimer(minutesOrMode, onTick, onExpire) {
    clearSleepTimer();
    sleep.onTick = onTick;
    sleep.onExpire = onExpire;
    if (minutesOrMode === "off" || minutesOrMode === 0) return;

    if (minutesOrMode === "chunk_end") {
      sleep.mode = "chunk_end";
      onTick?.("భాగం చివర");
      return;
    }

    const mins = Number(minutesOrMode);
    if (!mins || mins <= 0) return;
    sleep.mode = "minutes";
    sleep.endsAt = Date.now() + mins * 60 * 1000;
    onTick?.(formatRemaining(sleep.endsAt - Date.now()));
    sleep.intervalId = setInterval(() => {
      const rem = sleep.endsAt - Date.now();
      if (rem <= 0) {
        const cb = sleep.onExpire;
        clearSleepTimer();
        cb?.();
      } else {
        sleep.onTick?.(formatRemaining(rem));
      }
    }, 1000);
  }

  function consumeChunkEndSleep() {
    if (sleep.mode === "chunk_end") {
      clearSleepTimer();
      return true;
    }
    return false;
  }

  // --- Ambient Devotional Tanpura Drone (Web Audio API — 100% offline, zero external files) ---
  const tanpura = {
    ctx: null,
    masterGain: null,
    nodes: [],
    active: false,
  };

  function startTanpura() {
    if (tanpura.active) return true;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return false;
    try {
      const ctx = new AudioCtx();
      if (ctx.state === "suspended") ctx.resume().catch(() => {});
      const master = ctx.createGain();
      master.gain.setValueAtTime(0.0001, ctx.currentTime);
      master.gain.exponentialRampToValueAtTime(0.055, ctx.currentTime + 1.4);

      const filter = ctx.createBiquadFilter();
      filter.type = "lowpass";
      filter.frequency.value = 560;
      filter.connect(master);
      master.connect(ctx.destination);

      // Soothing C# (Sa-Pa-Sa) harmonic drone
      const freqs = [
        { hz: 138.59, type: "sine", gain: 0.48 },
        { hz: 207.65, type: "triangle", gain: 0.22 },
        { hz: 277.18, type: "sine", gain: 0.28 },
        { hz: 138.9, type: "sine", gain: 0.16 }, // slight natural chorus beat
      ];
      const nodes = [];
      for (const f of freqs) {
        const osc = ctx.createOscillator();
        const g = ctx.createGain();
        osc.type = f.type;
        osc.frequency.value = f.hz;
        g.gain.value = f.gain;
        osc.connect(g);
        g.connect(filter);
        osc.start();
        nodes.push(osc);
      }

      // Slow breath-like modulation
      const lfo = ctx.createOscillator();
      const lfoGain = ctx.createGain();
      lfo.frequency.value = 0.16;
      lfoGain.gain.value = 120;
      lfo.connect(lfoGain);
      lfoGain.connect(filter.frequency);
      lfo.start();
      nodes.push(lfo);

      tanpura.ctx = ctx;
      tanpura.masterGain = master;
      tanpura.nodes = nodes;
      tanpura.active = true;
      return true;
    } catch {
      return false;
    }
  }

  function stopTanpura() {
    if (!tanpura.active || !tanpura.ctx) return;
    const ctx = tanpura.ctx;
    const nodes = tanpura.nodes;
    const master = tanpura.masterGain;
    tanpura.active = false;
    tanpura.nodes = [];
    tanpura.ctx = null;
    tanpura.masterGain = null;
    try {
      master.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.5);
      setTimeout(() => {
        nodes.forEach((n) => {
          try {
            n.stop();
          } catch {
            // ignore
          }
        });
        ctx.close().catch(() => {});
      }, 600);
    } catch {
      ctx.close().catch(() => {});
    }
  }

  function toggleTanpura() {
    if (tanpura.active) {
      stopTanpura();
      return false;
    }
    return startTanpura();
  }

  // --- Share Helper ---
  async function shareText({ title, text }) {
    const sharePayload = `${text}\n\n— Moksha Music • త్రైత గ్రంథాలయ AI`;
    if (navigator.share) {
      try {
        await navigator.share({ title: title || "త్రైత గ్రంథాలయ AI", text: sharePayload });
        return "shared";
      } catch (err) {
        if (err && err.name === "AbortError") return "cancelled";
      }
    }
    if (navigator.clipboard?.writeText) {
      try {
        await navigator.clipboard.writeText(sharePayload);
        return "copied";
      } catch {
        // fallback below
      }
    }
    const waUrl = `https://wa.me/?text=${encodeURIComponent(sharePayload)}`;
    window.open(waUrl, "_blank", "noopener");
    return "whatsapp";
  }

  // --- Safe DOM Text Highlighting (XSS-safe, zero innerHTML) ---
  function renderHighlightedText(container, rawText, terms) {
    container.replaceChildren();
    const text = rawText || "";
    const clean = (terms || [])
      .map((t) => (t || "").trim())
      .filter((t) => t.length >= 2)
      .slice(0, 8);
    if (!clean.length || !text) {
      container.textContent = text;
      return;
    }
    const escaped = clean.map((t) => t.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"));
    const re = new RegExp(`(${escaped.join("|")})`, "gi");
    const parts = text.split(re);
    const frag = document.createDocumentFragment();
    for (let i = 0; i < parts.length; i++) {
      const part = parts[i];
      if (!part) continue;
      if (i % 2 === 1) {
        const m = document.createElement("mark");
        m.className = "hl-term";
        m.textContent = part;
        frag.appendChild(m);
      } else {
        frag.appendChild(document.createTextNode(part));
      }
    }
    container.appendChild(frag);
  }

  window.GranthaluFeatures = {
    loadBookmarks,
    isBookmarked,
    toggleBookmark,
    updateBookmarkNote,
    saveLastRead,
    getLastRead,
    saveDailyWisdom,
    getCachedDailyWisdom,
    getCachedAudioBlob,
    putCachedAudioBlob,
    startSleepTimer,
    clearSleepTimer,
    consumeChunkEndSleep,
    toggleTanpura,
    stopTanpura,
    isTanpuraActive: () => tanpura.active,
    shareText,
    renderHighlightedText,
  };
})();
