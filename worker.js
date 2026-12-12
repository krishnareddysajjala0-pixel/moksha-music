const QA_MODELS = ["gemini-3.6-flash", "gemini-2.5-flash", "gemini-flash-latest"];
const TTS_MODELS = ["gemini-2.5-flash-preview-tts", "gemini-3.8-flash-tts"];
const ALLOWED_VOICES = new Set(["Kore", "Aoede", "Puck", "Charon", "Zephyr"]);

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}

async function callGeminiWithFallback(models, apiKey, payload) {
  let lastStatus = 502;
  let lastMsg = "Gemini API request failed";
  for (const model of models) {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    const res = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Goog-Api-Key": apiKey,
      },
      body: JSON.stringify(payload),
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok) return data;
    lastStatus = res.status;
    lastMsg = data?.error?.message || `HTTP ${res.status}`;
    if (![404, 429, 500, 503].includes(res.status)) {
      const err = new Error(lastMsg);
      err.status = res.status;
      throw err;
    }
  }
  const err = new Error(lastMsg);
  err.status = lastStatus;
  throw err;
}

function pcmBase64ToWavBytes(b64Data, mimeType) {
  const binStr = atob(b64Data);
  const len = binStr.length;
  const raw = new Uint8Array(len);
  for (let i = 0; i < len; i++) raw[i] = binStr.charCodeAt(i);

  if (len >= 4 && raw[0] === 0x52 && raw[1] === 0x49 && raw[2] === 0x46 && raw[3] === 0x46) {
    return raw;
  }
  const rateMatch = (mimeType || "").match(/rate=(\d+)/);
  const rate = rateMatch ? parseInt(rateMatch[1], 10) : 24000;
  const wav = new ArrayBuffer(44 + len);
  const v = new DataView(wav);
  const writeStr = (off, s) => {
    for (let i = 0; i < s.length; i++) v.setUint8(off + i, s.charCodeAt(i));
  };
  writeStr(0, "RIFF");
  v.setUint32(4, 36 + len, true);
  writeStr(8, "WAVE");
  writeStr(12, "fmt ");
  v.setUint32(16, 16, true);
  v.setUint16(20, 1, true);
  v.setUint16(22, 1, true);
  v.setUint32(24, rate, true);
  v.setUint32(28, rate * 2, true);
  v.setUint16(32, 2, true);
  v.setUint16(34, 16, true);
  writeStr(36, "data");
  v.setUint32(40, len, true);
  new Uint8Array(wav, 44).set(raw);
  return new Uint8Array(wav);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const apiKey = (env.GEMINI_API_KEY || "").trim();

    if (url.pathname === "/api/edge-config" && request.method === "GET") {
      return jsonResponse({ edge_gemini: Boolean(apiKey) });
    }

    if (url.pathname === "/api/edge-gemini" && request.method === "POST") {
      if (!apiKey) {
        return jsonResponse({ detail: "Cloudflare Secret లో GEMINI_API_KEY సెట్ చేయలేదు." }, 503);
      }
      try {
        const body = await request.json();
        const models = body.scope === "tts" ? TTS_MODELS : QA_MODELS;
        const data = await callGeminiWithFallback(models, apiKey, body.payload);
        return jsonResponse(data);
      } catch (err) {
        return jsonResponse({ detail: err.message || "Gemini request failed" }, err.status || 502);
      }
    }

    if (url.pathname === "/api/edge-tts" && request.method === "POST") {
      if (!apiKey) {
        return jsonResponse({ detail: "Cloudflare Secret లో GEMINI_API_KEY సెట్ చేయలేదు." }, 503);
      }
      try {
        const body = await request.json();
        const clean = String(body.text || "")
          .replace(/[*#_`]+/g, " ")
          .replace(/\[REF\s*\d+]/g, "")
          .trim()
          .slice(0, 1200);
        if (!clean) return jsonResponse({ detail: "ఖాళీ టెక్స్ట్ ఇవ్వబడింది." }, 400);

        const voiceName = ALLOWED_VOICES.has(body.voice_name) ? body.voice_name : "Kore";
        const resp = await callGeminiWithFallback(TTS_MODELS, apiKey, {
          contents: [{ parts: [{ text: clean }] }],
          generationConfig: {
            responseModalities: ["AUDIO"],
            speechConfig: {
              voiceConfig: {
                prebuiltVoiceConfig: { voiceName },
              },
            },
          },
        });
        const parts = resp?.candidates?.[0]?.content?.parts || [];
        for (const part of parts) {
          if (part.inlineData?.data) {
            const wavBytes = pcmBase64ToWavBytes(part.inlineData.data, part.inlineData.mimeType);
            return new Response(wavBytes, {
              status: 200,
              headers: {
                "Content-Type": "audio/wav",
                "Cache-Control": "no-store",
              },
            });
          }
        }
        return jsonResponse({ detail: "Gemini TTS ఆడియో రాలేదు." }, 502);
      } catch (err) {
        return jsonResponse({ detail: err.message || "TTS failed" }, err.status || 502);
      }
    }

    if (url.pathname.startsWith("/api/")) {
      return jsonResponse({ detail: "API route not handled by edge worker" }, 404);
    }

    return env.ASSETS.fetch(request);
  },
};
