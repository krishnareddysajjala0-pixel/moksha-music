"""FastAPI server for Telugu Spiritual Library, Hybrid RAG Q&A, PDF Upload, and Audio Reader."""

from contextlib import asynccontextmanager
from datetime import date
from pathlib import Path
from typing import Any

from fastapi import FastAPI, File, Header, HTTPException, Query, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, Response
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from .config import get_settings
from .db import get_conn, init_db, upsert_book_with_chunks
from .ingest import ingest_directory
from .local_vectors import build_local_embeddings
from .rag import AskResponse, answer_question
from .text_processing import extract_pdf_to_text, parse_book_meta, split_into_chunks
from .tts import synthesize_telugu_speech, transcribe_telugu_audio


@asynccontextmanager
async def lifespan(_app: FastAPI):
    settings = get_settings()
    init_db(settings.db_path)
    # Auto-index from GRANTHALU_DIR if DB is empty and source dir exists
    with get_conn(settings.db_path) as conn:
        cnt = conn.execute("SELECT COUNT(*) FROM books").fetchone()[0]
    if cnt == 0 and settings.granthalu_dir.exists():
        ingest_directory(settings.granthalu_dir, settings.db_path)
    yield


app = FastAPI(title="Thraitha Granthalu AI API", version="1.0.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

WEB_DIR = Path(__file__).resolve().parent.parent.parent / "web"
GRANTHALU_WEB_DIR = WEB_DIR / "granthalu"
VENDOR_WEB_DIR = WEB_DIR / "vendor"
if GRANTHALU_WEB_DIR.exists():
    app.mount("/granthalu", StaticFiles(directory=GRANTHALU_WEB_DIR, html=True), name="granthalu-web")
if VENDOR_WEB_DIR.exists():
    app.mount("/vendor", StaticFiles(directory=VENDOR_WEB_DIR), name="vendor-web")
if WEB_DIR.exists():
    app.mount("/web", StaticFiles(directory=WEB_DIR), name="web")


@app.get("/", include_in_schema=False)
def serve_web_app() -> FileResponse:
    """Serve Moksha Music Web App (with embedded Granthalu AI button)."""
    index_file = WEB_DIR / "index.html"
    if not index_file.exists():
        raise HTTPException(status_code=404, detail="Web UI ఫైళ్లు కనుగొనబడలేదు.")
    return FileResponse(index_file)


@app.get("/icon-512.png", include_in_schema=False)
def serve_icon() -> FileResponse:
    icon_file = WEB_DIR / "icon-512.png"
    if not icon_file.exists():
        raise HTTPException(status_code=404, detail="Icon not found")
    return FileResponse(icon_file)


@app.get("/privacy.html", include_in_schema=False)
def serve_privacy() -> FileResponse:
    priv_file = WEB_DIR / "privacy.html"
    if not priv_file.exists():
        raise HTTPException(status_code=404, detail="Privacy page not found")
    return FileResponse(priv_file)


@app.get("/manifest.json", include_in_schema=False)
def serve_manifest() -> FileResponse:
    mf = WEB_DIR / "manifest.json"
    if not mf.exists():
        raise HTTPException(status_code=404, detail="Manifest not found")
    return FileResponse(mf, media_type="application/manifest+json")


@app.get("/sw.js", include_in_schema=False)
def serve_sw() -> FileResponse:
    sw = WEB_DIR / "sw.js"
    if not sw.exists():
        raise HTTPException(status_code=404, detail="Service worker not found")
    return FileResponse(sw, media_type="application/javascript")


class AskRequest(BaseModel):
    question: str = Field(..., min_length=1, max_length=1000)
    top_k: int = Field(default=12, ge=1, le=25)
    history: list[dict[str, str]] = Field(default_factory=list, max_length=8)
    ai_provider: str = Field(default="auto")


@app.get("/api/daily-wisdom")
def daily_wisdom() -> dict[str, Any]:
    """Return a deterministic daily Telugu devotional quote from the library."""
    settings = get_settings()
    today_key = int(date.today().strftime("%Y%m%d"))
    with get_conn(settings.db_path) as conn:
        total = int(conn.execute("SELECT COUNT(*) FROM chunks WHERE length(content) BETWEEN 180 AND 900").fetchone()[0])
        if total == 0:
            raise HTTPException(status_code=404, detail="గ్రంథ భాగాలు అందుబాటులో లేవు")
        offset = today_key % total
        row = conn.execute(
            """
            SELECT c.book_id, b.book_number, b.title_te, c.chunk_index, c.heading, c.page_label, c.content
            FROM chunks c
            JOIN books b ON b.id = c.book_id
            WHERE length(c.content) BETWEEN 180 AND 900
            ORDER BY c.id
            LIMIT 1 OFFSET ?
            """,
            (offset,),
        ).fetchone()
    text = " ".join(row["content"].split())
    quote = text if len(text) <= 260 else text[:259].rstrip() + "…"
    return {
        "date": date.today().isoformat(),
        "book_id": int(row["book_id"]),
        "book_number": row["book_number"],
        "book_title": row["title_te"],
        "chunk_index": int(row["chunk_index"]),
        "heading": row["heading"],
        "page_label": row["page_label"],
        "quote": quote,
    }


class TtsRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=2000)
    voice_name: str = Field(default="Kore")
    engine: str = Field(default="gemini")


@app.get("/api/health")
def health() -> dict[str, Any]:
    settings = get_settings()
    init_db(settings.db_path)
    with get_conn(settings.db_path) as conn:
        books_count = int(conn.execute("SELECT COUNT(*) FROM books").fetchone()[0])
        chunks_count = int(conn.execute("SELECT COUNT(*) FROM chunks").fetchone()[0])
        emb_count = int(conn.execute("SELECT COUNT(*) FROM chunk_embeddings").fetchone()[0])
    return {
        "status": "ok",
        "books_count": books_count,
        "chunks_count": chunks_count,
        "embeddings_count": emb_count,
        "gemini_configured": settings.has_gemini_key,
        "sarvam_configured": settings.has_sarvam_key,
        "model": settings.gemini_model,
    }


@app.get("/api/books")
def list_books(q: str = Query(default="")) -> dict[str, Any]:
    settings = get_settings()
    with get_conn(settings.db_path) as conn:
        if q.strip():
            like = f"%{q.strip()}%"
            rows = conn.execute(
                """
                SELECT id, book_number, title_te, filename, total_chunks, total_chars, source_type
                FROM books
                WHERE title_te LIKE ? OR filename LIKE ?
                ORDER BY COALESCE(book_number, 999999), id
                """,
                (like, like),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT id, book_number, title_te, filename, total_chunks, total_chars, source_type
                FROM books
                ORDER BY COALESCE(book_number, 999999), id
                """
            ).fetchall()
    return {"books": [dict(r) for r in rows]}


@app.get("/api/books/{book_id}")
def get_book(book_id: int) -> dict[str, Any]:
    settings = get_settings()
    with get_conn(settings.db_path) as conn:
        book = conn.execute(
            "SELECT id, book_number, title_te, filename, total_chunks, total_chars, source_type FROM books WHERE id = ?",
            (book_id,),
        ).fetchone()
        if not book:
            raise HTTPException(status_code=404, detail="పుస్తకం కనుగొనబడలేదు")
        toc = conn.execute(
            """
            SELECT MIN(chunk_index) AS start_chunk, heading, page_label
            FROM chunks
            WHERE book_id = ?
            GROUP BY heading
            ORDER BY start_chunk
            """,
            (book_id,),
        ).fetchall()
    return {"book": dict(book), "toc": [dict(r) for r in toc]}


@app.get("/api/books/{book_id}/chunks")
def get_book_chunks(
    book_id: int,
    offset: int = Query(default=0, ge=0),
    limit: int = Query(default=20, ge=1, le=100),
) -> dict[str, Any]:
    settings = get_settings()
    with get_conn(settings.db_path) as conn:
        book = conn.execute("SELECT id, title_te, total_chunks FROM books WHERE id = ?", (book_id,)).fetchone()
        if not book:
            raise HTTPException(status_code=404, detail="పుస్తకం కనుగొనబడలేదు")
        rows = conn.execute(
            """
            SELECT id, book_id, chunk_index, heading, page_label, content
            FROM chunks
            WHERE book_id = ? AND chunk_index >= ?
            ORDER BY chunk_index
            LIMIT ?
            """,
            (book_id, offset, limit),
        ).fetchall()
    return {
        "book_id": book_id,
        "book_title": book["title_te"],
        "total_chunks": int(book["total_chunks"]),
        "offset": offset,
        "chunks": [dict(r) for r in rows],
    }


@app.post("/api/ask", response_model=AskResponse)
def ask(
    req: AskRequest,
    x_sarvam_key: str | None = Header(default=None, alias="X-Sarvam-Key"),
) -> AskResponse:
    settings = get_settings()
    with get_conn(settings.db_path) as conn:
        return answer_question(
            conn,
            req.question.strip(),
            settings,
            top_k=req.top_k,
            history=req.history,
            ai_provider=req.ai_provider,
            sarvam_api_key=(x_sarvam_key or "").strip(),
        )


@app.post("/api/tts")
def text_to_speech(
    req: TtsRequest,
    x_sarvam_key: str | None = Header(default=None, alias="X-Sarvam-Key"),
) -> Response:
    """Synthesize natural Telugu audio (Edge Neural, Sarvam AI Bulbul, or Gemini TTS with gTTS fallback)."""
    settings = get_settings()
    try:
        audio_bytes, mime_type = synthesize_telugu_speech(
            req.text,
            settings,
            voice_name=req.voice_name,
            engine=req.engine,
            sarvam_api_key=(x_sarvam_key or "").strip(),
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"వాయిస్ తయారీలో సమస్య: {exc}") from exc
    return Response(content=audio_bytes, media_type=mime_type)


@app.post("/api/stt")
async def speech_to_text(
    audio: UploadFile = File(...),
    x_sarvam_key: str | None = Header(default=None, alias="X-Sarvam-Key"),
) -> dict[str, str]:
    """Transcribe spoken Telugu audio into text via Sarvam AI saaras:v3 (with Gemini fallback)."""
    settings = get_settings()
    raw = await audio.read()
    try:
        text = transcribe_telugu_audio(
            raw,
            audio.content_type or "audio/webm",
            settings,
            sarvam_api_key=(x_sarvam_key or "").strip(),
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"వాయిస్ గుర్తింపులో సమస్య: {exc}") from exc
    return {"text": text}


@app.post("/api/books/upload")
async def upload_book(file: UploadFile = File(...)) -> dict[str, Any]:
    """Upload a Telugu .pdf or .txt file, extract clean Unicode text, and index it."""
    settings = get_settings()
    filename = Path(file.filename or "uploaded_book").name
    ext = Path(filename).suffix.lower()
    if ext not in (".pdf", ".txt"):
        raise HTTPException(status_code=400, detail="కేవలం .pdf లేదా .txt ఫైళ్లు మాత్రమే అప్‌లోడ్ చేయగలరు.")

    raw_bytes = await file.read()
    if not raw_bytes:
        raise HTTPException(status_code=400, detail="ఖాళీ ఫైల్ అప్‌లోడ్ చేయబడింది.")

    if ext == ".txt":
        text = raw_bytes.decode("utf-8-sig", errors="replace").strip()
        source_type = "txt"
    else:
        gemini_client = None
        if settings.has_gemini_key:
            from google import genai
            gemini_client = genai.Client(api_key=settings.gemini_api_key)
        try:
            text = extract_pdf_to_text(raw_bytes, gemini_client=gemini_client, model=settings.gemini_model)
        except ValueError as exc:
            raise HTTPException(status_code=422, detail=str(exc)) from exc
        source_type = "pdf"

    if not text.strip():
        raise HTTPException(status_code=422, detail="ఈ ఫైల్ నుండి తెలుగు టెక్స్ట్ తీయలేకపోయాము.")

    book_num, title_te = parse_book_meta(filename, text)
    chunks = split_into_chunks(text, title_te)
    init_db(settings.db_path)
    with get_conn(settings.db_path) as conn:
        book_id = upsert_book_with_chunks(
            conn,
            book_number=book_num,
            title_te=title_te,
            filename=filename,
            source_type=source_type,
            chunks=chunks,
            total_chars=len(text),
        )
        conn.commit()
        build_local_embeddings(conn)

    return {
        "status": "indexed",
        "book_id": book_id,
        "title_te": title_te,
        "total_chunks": len(chunks),
        "total_chars": len(text),
    }
