"""Telugu Neural Text-to-Speech (Edge Neural, Sarvam AI Bulbul, Gemini TTS + gTTS fallback) and STT helper."""

import asyncio
import base64
from collections import OrderedDict
import io
import re
import threading
import wave
from typing import Any

import httpx

from .config import Settings

_TTS_MODELS = (
    "gemini-3.8-flash-lite-tts",
    "gemini-3.8-flash-tts",
    "gemini-3.1-flash-tts-preview",
)

_STT_MODELS = (
    "gemini-3.6-flash",
    "gemini-3.5-flash",
    "gemini-3.8-flash",
    "gemini-flash-latest",
)

_ALLOWED_VOICES = {"Kore", "Aoede", "Puck", "Charon", "Zephyr"}
_ALLOWED_EDGE_VOICES = {"te-IN-MohanNeural", "te-IN-ShrutiNeural"}
_ALLOWED_SARVAM_SPEAKERS = {
    "tarun_te_narration",
    "kavitha_te_narration",
    "kavitha_te_conversation",
    "pooja_te_conversation",
    "shubh",
    "priya",
    "ishita",
}

_CACHE_LOCK = threading.Lock()
_AUDIO_CACHE: OrderedDict[tuple[str, str], tuple[bytes, str]] = OrderedDict()
_CLIENT_CACHE: dict[str, Any] = {}
_MAX_CACHE_ITEMS = 120
_WORKING_TTS_MODEL: str | None = None
_WORKING_STT_MODEL: str | None = None


def _get_genai_client(api_key: str) -> Any:
    with _CACHE_LOCK:
        client = _CLIENT_CACHE.get(api_key)
        if client is None:
            from google import genai
            client = genai.Client(api_key=api_key)
            _CLIENT_CACHE[api_key] = client
        return client


def _clean_for_tts(text: str) -> str:
    cleaned = re.sub(r"[*#_`]+", " ", text)
    cleaned = re.sub(r"\[REF\s*\d+\]", "", cleaned)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned[:1500]


def _ensure_wav_bytes(data: bytes, mime_type: str) -> tuple[bytes, str]:
    if data[:4] == b"RIFF" and b"WAVE" in data[:16]:
        return data, "audio/wav"
    if "l16" in mime_type.lower() or "pcm" in mime_type.lower():
        rate_match = re.search(r"rate=(\d+)", mime_type)
        sample_rate = int(rate_match.group(1)) if rate_match else 24000
        buf = io.BytesIO()
        with wave.open(buf, "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(sample_rate)
            wf.writeframes(data)
        return buf.getvalue(), "audio/wav"
    return data, mime_type or "audio/wav"


def _synthesize_edge_neural(text: str, voice_name: str) -> tuple[bytes, str]:
    """Synthesize free, fast Telugu neural speech via Microsoft Edge TTS."""
    import edge_tts

    safe_edge = voice_name if voice_name in _ALLOWED_EDGE_VOICES else "te-IN-MohanNeural"

    async def _run() -> bytes:
        comm = edge_tts.Communicate(text, safe_edge)
        buf = io.BytesIO()
        async for chunk in comm.stream():
            if chunk.get("type") == "audio" and chunk.get("data"):
                buf.write(chunk["data"])
        return buf.getvalue()

    try:
        asyncio.get_running_loop()
        # Run in a fresh worker thread if called inside an active event loop
        box: dict[str, Any] = {}

        def _worker() -> None:
            try:
                box["data"] = asyncio.run(_run())
            except Exception as exc:
                box["err"] = exc

        th = threading.Thread(target=_worker, daemon=True)
        th.start()
        th.join(timeout=25)
        if "err" in box:
            raise box["err"]
        audio = box.get("data", b"")
    except RuntimeError:
        audio = asyncio.run(_run())

    if not audio:
        raise RuntimeError("Edge Neural TTS ఆడియో రాలేదు.")
    return audio, "audio/mpeg"


def _synthesize_sarvam_bulbul(text: str, speaker: str, api_key: str) -> tuple[bytes, str]:
    """Synthesize native Indian Telugu narration via Sarvam AI Bulbul v4 Flash (MP3)."""
    clean_key = (api_key or "").strip()
    if not clean_key:
        raise ValueError("Sarvam AI వాయిస్ కోసం సెట్టింగ్‌లలో Sarvam API Key ఇవ్వండి (లేదా backend/.env లో SARVAM_API_KEY పెట్టండి).")

    sp = (speaker or "tarun_te_narration").lower().strip()
    safe_speaker = sp if sp in _ALLOWED_SARVAM_SPEAKERS else "tarun_te_narration"
    model_name = "bulbul:v3" if safe_speaker in {"shubh", "priya", "ishita"} else "bulbul:v4-flash"

    url = "https://api.sarvam.ai/text-to-speech"
    headers = {"api-subscription-key": clean_key, "Content-Type": "application/json"}
    payload: dict[str, Any] = {
        "text": text[:2400],
        "language_code": "te-IN",
        "model": model_name,
        "speaker": safe_speaker,
        "output_audio_codec": "mp3",
        "enable_cached_responses": True,
    }
    with httpx.Client(timeout=25.0) as client:
        res = client.post(url, headers=headers, json=payload)
        if res.status_code >= 400:
            raise RuntimeError(f"Sarvam AI HTTP {res.status_code}: {res.text[:160]}")
        data = res.json()

    audios = data.get("audios") or []
    if not audios:
        raise RuntimeError("Sarvam AI నుండి ఆడియో రాలేదు.")
    return base64.b64decode(audios[0]), "audio/mpeg"


def synthesize_telugu_speech(
    text: str,
    settings: Settings,
    voice_name: str = "Kore",
    engine: str = "gemini",
    sarvam_api_key: str = "",
) -> tuple[bytes, str]:
    """Generate natural Telugu speech audio bytes and MIME type."""
    clean = _clean_for_tts(text)
    if not clean:
        raise ValueError("చదవడానికి ఖాళీ టెక్స్ట్ ఇవ్వబడింది.")

    eng = (engine or "gemini").lower().strip()
    if eng == "server":
        eng = "gemini"

    if eng == "edge":
        safe_voice = voice_name if voice_name in _ALLOWED_EDGE_VOICES else "te-IN-MohanNeural"
    elif eng == "sarvam":
        safe_voice = voice_name.lower() if voice_name and voice_name.lower() in _ALLOWED_SARVAM_SPEAKERS else "tarun_te_narration"
    else:
        eng = "gemini"
        safe_voice = voice_name if voice_name in _ALLOWED_VOICES else "Kore"

    cache_key = (eng, safe_voice, clean)
    with _CACHE_LOCK:
        cached = _AUDIO_CACHE.get(cache_key)
        if cached is not None:
            _AUDIO_CACHE.move_to_end(cache_key)
            return cached

    result: tuple[bytes, str] | None = None

    if eng == "edge":
        result = _synthesize_edge_neural(clean, safe_voice)
    elif eng == "sarvam":
        key_to_use = (sarvam_api_key or "").strip() or settings.sarvam_api_key
        result = _synthesize_sarvam_bulbul(clean, safe_voice, key_to_use)
    else:
        global _WORKING_TTS_MODEL
        if settings.has_gemini_key:
            from google.genai import types

            client = _get_genai_client(settings.gemini_api_key)
            candidates_order = (
                ([_WORKING_TTS_MODEL] + [m for m in _TTS_MODELS if m != _WORKING_TTS_MODEL])
                if _WORKING_TTS_MODEL
                else list(_TTS_MODELS)
            )
            for model_name in candidates_order:
                try:
                    resp = client.models.generate_content(
                        model=model_name,
                        contents=clean,
                        config=types.GenerateContentConfig(
                            response_modalities=["AUDIO"],
                            speech_config=types.SpeechConfig(
                                voice_config=types.VoiceConfig(
                                    prebuilt_voice_config=types.PrebuiltVoiceConfig(voice_name=safe_voice)
                                )
                            ),
                        ),
                    )
                    candidates = getattr(resp, "candidates", None) or []
                    if candidates:
                        parts = getattr(candidates[0].content, "parts", None) or []
                        for part in parts:
                            inline = getattr(part, "inline_data", None)
                            if inline and inline.data:
                                result = _ensure_wav_bytes(inline.data, inline.mime_type or "audio/wav")
                                _WORKING_TTS_MODEL = model_name
                                break
                    if result is not None:
                        break
                except Exception:
                    continue

        if result is None:
            from gtts import gTTS

            buf = io.BytesIO()
            gTTS(text=clean, lang="te").write_to_fp(buf)
            result = (buf.getvalue(), "audio/mpeg")

    with _CACHE_LOCK:
        _AUDIO_CACHE[cache_key] = result
        while len(_AUDIO_CACHE) > _MAX_CACHE_ITEMS:
            _AUDIO_CACHE.popitem(last=False)

    return result


def _transcribe_with_sarvam(audio_bytes: bytes, mime_type: str, api_key: str) -> str:
    """Transcribe spoken Telugu audio quickly via Sarvam AI saaras:v3."""
    ext = "webm"
    low = (mime_type or "").lower()
    if "wav" in low:
        ext = "wav"
    elif "mp3" in low or "mpeg" in low:
        ext = "mp3"
    elif "ogg" in low:
        ext = "ogg"
    elif "mp4" in low or "m4a" in low:
        ext = "m4a"

    with httpx.Client(timeout=25.0) as client:
        res = client.post(
            "https://api.sarvam.ai/speech-to-text",
            headers={"api-subscription-key": api_key},
            files={"file": (f"question.{ext}", audio_bytes, mime_type or "audio/webm")},
            data={"model": "saaras:v3", "mode": "transcribe", "language_code": "te-IN"},
        )
        if res.status_code >= 400:
            raise RuntimeError(f"Sarvam STT HTTP {res.status_code}: {res.text[:160]}")
        data = res.json()
    return (data.get("transcript") or "").strip()


def transcribe_telugu_audio(
    audio_bytes: bytes,
    mime_type: str,
    settings: Settings,
    sarvam_api_key: str = "",
) -> str:
    """Transcribe Telugu spoken audio via Sarvam AI saaras:v3 (fast & native) with Gemini fallback."""
    if not audio_bytes:
        raise ValueError("ఖాళీ ఆడియో రికార్డు అయింది.")

    sar_key = (sarvam_api_key or "").strip() or settings.sarvam_api_key
    if sar_key:
        try:
            text = _transcribe_with_sarvam(audio_bytes, mime_type, sar_key)
            if text:
                return text
        except Exception:
            if not settings.has_gemini_key:
                raise

    if not settings.has_gemini_key:
        raise ValueError("వాయిస్ గుర్తింపు కోసం సెట్టింగ్‌లలో Sarvam API Key లేదా Gemini API Key ఇవ్వండి.")

    from google.genai import types

    client = _get_genai_client(settings.gemini_api_key)
    prompt = (
        "Listen to this spoken Telugu spiritual/devotional question and transcribe it accurately "
        "in clean UTF-8 Telugu script. Return only the transcribed Telugu text without commentary."
    )
    global _WORKING_STT_MODEL
    last_exc: Exception | None = None
    stt_order = (
        ([_WORKING_STT_MODEL] + [m for m in _STT_MODELS if m != _WORKING_STT_MODEL])
        if _WORKING_STT_MODEL
        else list(_STT_MODELS)
    )
    for model_name in stt_order:
        try:
            resp = client.models.generate_content(
                model=model_name,
                contents=[
                    types.Part.from_bytes(data=audio_bytes, mime_type=mime_type or "audio/webm"),
                    prompt,
                ],
            )
            _WORKING_STT_MODEL = model_name
            return (resp.text or "").strip()
        except Exception as exc:
            last_exc = exc
            msg = str(exc)
            if any(code in msg for code in ("503", "UNAVAILABLE", "404", "NOT_FOUND", "429")):
                continue
            raise
    if last_exc is not None:
        raise last_exc
    return ""
