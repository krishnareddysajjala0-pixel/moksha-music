"""Hybrid search (SQLite FTS5 trigram + optional Gemini embeddings) and grounded Q&A agent."""

from dataclasses import dataclass
import json
import re
import sqlite3
from typing import Any

import httpx
import numpy as np
from pydantic import BaseModel, Field

from .config import Settings
from .local_vectors import LOCAL_VECTOR_MODEL, encode_texts


_MATRIX_CACHE: dict[tuple[str, str], tuple[int, list[int], np.ndarray]] = {}


_STOPWORDS = {
    "ఏమిటి", "ఎవరు", "ఎక్కడ", "ఎప్పుడు", "ఎందుకు", "ఎలా", "గురించి", "అంటే",
    "చెప్పు", "చెప్పండి", "తెలుపు", "తెలపండి", "ఉంది", "ఉన్నాయి", "ఉన్నవి", "వివరించు",
    "వివరించండి", "పుస్తకం", "పుస్తకము", "గ్రంథం", "గ్రంథము", "బిగ్గరగా", "చదువు", "వినిపించు",
    "what", "who", "where", "when", "why", "how", "is", "are", "the", "a", "an",
    "in", "of", "to", "for", "and", "or", "about", "tell", "me", "explain",
    "book", "books", "read", "aloud", "loudly", "please", "meaning",
}

_READ_TRIGGERS = (
    "చదువు", "చదివి", "వినిపించు", "బిగ్గరగా", "ఆడియో",
    "read aloud", "read loudly", "read the book", "read this book", "play book",
)


@dataclass(frozen=True)
class RetrievedChunk:
    chunk_id: int
    book_id: int
    book_number: int | None
    book_title: str
    chunk_index: int
    heading: str
    page_label: str
    content: str
    score: float


class ReferenceOut(BaseModel):
    book_id: int
    book_number: int | None = None
    book_title: str
    chunk_index: int
    heading: str
    page_label: str = ""
    excerpt: str


class AskResponse(BaseModel):
    answer_telugu: str
    spoken_reply: str
    intent: str = "qa"  # "qa" or "read_book"
    read_book_id: int | None = None
    read_book_title: str | None = None
    read_start_chunk: int = 0
    references: list[ReferenceOut] = Field(default_factory=list)
    used_gemini: bool = False


class _GeminiRefPick(BaseModel):
    ref_index: int
    quote: str


class _GeminiGroundedOutput(BaseModel):
    answer_telugu: str
    spoken_reply: str
    selected_refs: list[_GeminiRefPick] = Field(default_factory=list)


_ROMAN_TO_TELUGU: dict[str, tuple[str, ...]] = {
    "buddi": ("బుద్ధి", "బుద్ది"),
    "buddhi": ("బుద్ధి",),
    "budhi": ("బుద్ధి",),
    "intellect": ("బుద్ధి", "వివేకము"),
    "manasu": ("మనస్సు", "మనసు"),
    "manassu": ("మనస్సు",),
    "mind": ("మనస్సు", "మనసు"),
    "chittam": ("చిత్తము", "చిత్తం"),
    "aham": ("అహము", "అహంకారము"),
    "ahankaram": ("అహంకారము", "అహము"),
    "atma": ("ఆత్మ",),
    "aatma": ("ఆత్మ",),
    "jeevatma": ("జీవాత్మ",),
    "paramatma": ("పరమాత్మ",),
    "devudu": ("దేవుడు", "భగవంతుడు"),
    "karma": ("కర్మ", "కర్మము"),
    "gnanam": ("జ్ఞానము", "జ్ఞానం"),
    "jnanam": ("జ్ఞానము", "జ్ఞానం"),
    "bhakti": ("భక్తి",),
    "moksham": ("మోక్షము", "మోక్షం"),
    "moksha": ("మోక్షము", "మోక్షం"),
    "dhyanam": ("ధ్యానము", "ధ్యానం"),
    "thraitham": ("త్రైత", "త్రైత సిద్ధాంతము"),
    "bhagavadgita": ("భగవద్గీత",),
    "yagnam": ("యజ్ఞము", "యజ్ఞములు"),
    "yajnam": ("యజ్ఞము", "యజ్ఞములు"),
    "dharmam": ("ధర్మము", "ధర్మం"),
    "guruvu": ("గురువు",),
    "guru": ("గురువు",),
}


def _clean_terms(query: str) -> list[str]:
    """Extract clean content words/phrases safe for SQLite FTS5 trigram queries."""
    tokens = re.findall(r"[\u0c00-\u0c7fa-zA-Z0-9]+", query)
    kept = [t for t in tokens if len(t) >= 2 and t.lower() not in _STOPWORDS]
    # Deduplicate preserving order and expand common Romanized Telugu words
    seen: set[str] = set()
    out: list[str] = []
    for t in kept:
        low = t.lower()
        for te in _ROMAN_TO_TELUGU.get(low, ()):
            if te not in seen:
                seen.add(te)
                out.append(te)
        if low not in seen:
            seen.add(low)
            out.append(t)
    return out[:12]


def detect_read_book_intent(conn: sqlite3.Connection, question: str) -> tuple[int, str] | None:
    """Detect if the user asked to read a specific book aloud and match it in DB."""
    q_low = question.lower()
    if not any(tr in q_low for tr in _READ_TRIGGERS):
        return None

    books = conn.execute("SELECT id, book_number, title_te, filename FROM books").fetchall()
    q_terms = set(_clean_terms(question))
    if not q_terms:
        return None

    best_score = 0.0
    best_book: tuple[int, str] | None = None
    for b in books:
        title = b["title_te"]
        # Direct substring match
        if len(title) >= 3 and title.lower() in q_low:
            return int(b["id"]), title
        b_terms = set(_clean_terms(title + " " + b["filename"]))
        if not b_terms:
            continue
        overlap = len(q_terms & b_terms)
        if overlap > 0:
            score = overlap / max(1, len(b_terms))
            if overlap >= 1 and score > best_score:
                best_score = score
                best_book = (int(b["id"]), title)

    if best_book and best_score >= 0.4:
        return best_book
    return None


_FALLBACK_MODELS = (
    "gemini-3.6-flash",
    "gemini-3.5-flash",
    "gemini-3.8-flash",
    "gemini-flash-latest",
)


def _generate_with_fallback(client: Any, primary_model: str, contents: Any, config: Any = None) -> Any:
    """Call Gemini generate_content, falling back to healthy flash models on transient 503/404 errors."""
    candidates = list(dict.fromkeys([primary_model, *_FALLBACK_MODELS]))
    last_exc: Exception | None = None
    for model_name in candidates:
        try:
            return client.models.generate_content(model=model_name, contents=contents, config=config)
        except Exception as exc:
            last_exc = exc
            msg = str(exc)
            if any(code in msg for code in ("503", "UNAVAILABLE", "404", "NOT_FOUND", "429", "RESOURCE_EXHAUSTED")):
                continue
            raise
    if last_exc is not None:
        raise last_exc
    raise RuntimeError("No Gemini models configured")


def _expand_query_terms(question: str, settings: Settings) -> list[str]:
    """Use Gemini flash to expand Telugu/English questions into key Telugu spiritual search terms."""
    if not settings.has_gemini_key:
        return []
    try:
        from google import genai
        client = genai.Client(api_key=settings.gemini_api_key)
        resp = _generate_with_fallback(
            client,
            settings.gemini_model,
            (
                "For this spiritual/devotional question about Thraitha Siddhantham Telugu books, "
                "give 5 to 7 relevant Telugu keywords or synonyms (comma-separated, Telugu script only, no explanation):\n"
                f"Question: {question}"
            ),
        )
        return _clean_terms(resp.text or "")
    except Exception:
        return []


def _fts_search(conn: sqlite3.Connection, terms: list[str], limit: int = 80) -> list[RetrievedChunk]:
    """Run SQLite FTS5 trigram search (with LIKE fallback for <3-char Telugu terms)."""
    tri_terms = [t for t in terms if len(t) >= 3]
    candidates: list[RetrievedChunk] = []

    if tri_terms:
        fts_expr = " OR ".join('"' + t.replace('"', "") + '"' for t in tri_terms)
        rows = conn.execute(
            """
            SELECT c.id AS chunk_id, b.id AS book_id, b.book_number, b.title_te,
                   c.chunk_index, c.heading, c.page_label, c.content,
                   bm25(chunks_fts, 1.0, 2.0, 2.5) AS rank_score
            FROM chunks_fts
            JOIN chunks c ON c.id = chunks_fts.rowid
            JOIN books b ON b.id = c.book_id
            WHERE chunks_fts MATCH ?
            ORDER BY rank_score
            LIMIT ?
            """,
            (fts_expr, limit),
        ).fetchall()
        for r in rows:
            # Count how many distinct query terms match in content/title for stronger multi-term ranking
            hay = f"{r['title_te']} {r['heading']} {r['content']}".lower()
            term_hits = sum(1 for t in terms if t.lower() in hay)
            score = term_hits * 2.0 + max(0.0, -float(r["rank_score"])) * 0.1
            candidates.append(
                RetrievedChunk(
                    chunk_id=int(r["chunk_id"]),
                    book_id=int(r["book_id"]),
                    book_number=r["book_number"],
                    book_title=r["title_te"],
                    chunk_index=int(r["chunk_index"]),
                    heading=r["heading"],
                    page_label=r["page_label"],
                    content=r["content"],
                    score=score,
                )
            )
    elif terms:
        like_clauses = " OR ".join("c.content LIKE ?" for _ in terms)
        params: list[Any] = [f"%{t}%" for t in terms] + [limit]
        rows = conn.execute(
            f"""
            SELECT c.id AS chunk_id, b.id AS book_id, b.book_number, b.title_te,
                   c.chunk_index, c.heading, c.page_label, c.content
            FROM chunks c
            JOIN books b ON b.id = c.book_id
            WHERE {like_clauses}
            LIMIT ?
            """,
            params,
        ).fetchall()
        for r in rows:
            hay = f"{r['title_te']} {r['content']}".lower()
            term_hits = sum(1 for t in terms if t.lower() in hay)
            candidates.append(
                RetrievedChunk(
                    chunk_id=int(r["chunk_id"]),
                    book_id=int(r["book_id"]),
                    book_number=r["book_number"],
                    book_title=r["title_te"],
                    chunk_index=int(r["chunk_index"]),
                    heading=r["heading"],
                    page_label=r["page_label"],
                    content=r["content"],
                    score=float(term_hits),
                )
            )

    candidates.sort(key=lambda c: c.score, reverse=True)
    return candidates


def _load_cached_matrix(
    conn: sqlite3.Connection, db_key: str, model_name: str
) -> tuple[list[int], np.ndarray] | None:
    cnt_row = conn.execute(
        "SELECT COUNT(*) AS cnt FROM chunk_embeddings WHERE model = ?",
        (model_name,),
    ).fetchone()
    cnt = int(cnt_row["cnt"]) if cnt_row else 0
    if cnt == 0:
        return None

    cache_key = (db_key, model_name)
    cached = _MATRIX_CACHE.get(cache_key)
    if cached is not None and cached[0] == cnt:
        return cached[1], cached[2]

    rows = conn.execute(
        "SELECT chunk_id, vector FROM chunk_embeddings WHERE model = ? ORDER BY chunk_id",
        (model_name,),
    ).fetchall()
    if not rows:
        return None
    chunk_ids = [int(r["chunk_id"]) for r in rows]
    matrix = np.vstack([np.frombuffer(r["vector"], dtype=np.float32) for r in rows])
    _MATRIX_CACHE[cache_key] = (cnt, chunk_ids, matrix)
    return chunk_ids, matrix


def _vector_rerank_or_search(
    conn: sqlite3.Connection,
    expanded_query: str,
    settings: Settings,
    fts_candidates: list[RetrievedChunk],
    limit: int = 40,
) -> list[RetrievedChunk]:
    """Boost or retrieve chunks using Gemini embeddings if populated, else local Telugu subword vectors."""
    db_key = str(settings.db_path)

    q_vec: np.ndarray | None = None
    loaded: tuple[list[int], np.ndarray] | None = None

    # Prefer Gemini semantic embeddings if fully indexed (>80% of chunks)
    total_chunks_row = conn.execute("SELECT COUNT(*) AS cnt FROM chunks").fetchone()
    total_chunks = int(total_chunks_row["cnt"]) if total_chunks_row else 0
    if settings.has_gemini_key:
        gem_loaded = _load_cached_matrix(conn, db_key, settings.embedding_model)
        if gem_loaded and len(gem_loaded[0]) >= max(1, int(total_chunks * 0.8)):
            try:
                from google import genai
                from google.genai import types
                client = genai.Client(api_key=settings.gemini_api_key)
                q_resp = client.models.embed_content(
                    model=settings.embedding_model,
                    contents=expanded_query,
                    config=types.EmbedContentConfig(task_type="RETRIEVAL_QUERY"),
                )
                vec = np.asarray(q_resp.embeddings[0].values, dtype=np.float32)
                norm = np.linalg.norm(vec)
                q_vec = (vec / norm) if norm > 0 else vec
                loaded = gem_loaded
            except Exception:
                loaded = None

    # Fast local subword vector search (works across all 25,551 chunks with zero API quota limits)
    if loaded is None:
        local_loaded = _load_cached_matrix(conn, db_key, LOCAL_VECTOR_MODEL)
        if local_loaded is not None:
            q_vec = encode_texts([expanded_query])[0]
            loaded = local_loaded

    if loaded is None or q_vec is None:
        return fts_candidates

    try:
        chunk_ids, matrix = loaded
        sims = matrix @ q_vec
        top_idx = np.argsort(sims)[::-1][:limit]

        fts_map = {c.chunk_id: c for c in fts_candidates}
        merged: dict[int, RetrievedChunk] = dict(fts_map)
        for idx in top_idx:
            cid = chunk_ids[int(idx)]
            sim_score = max(0.0, float(sims[int(idx)])) * 6.0
            if cid in merged:
                prev = merged[cid]
                merged[cid] = RetrievedChunk(**{**prev.__dict__, "score": prev.score + sim_score})
            else:
                row = conn.execute(
                    """
                    SELECT c.id AS chunk_id, b.id AS book_id, b.book_number, b.title_te,
                           c.chunk_index, c.heading, c.page_label, c.content
                    FROM chunks c JOIN books b ON b.id = c.book_id
                    WHERE c.id = ?
                    """,
                    (cid,),
                ).fetchone()
                if row:
                    merged[cid] = RetrievedChunk(
                        chunk_id=int(row["chunk_id"]),
                        book_id=int(row["book_id"]),
                        book_number=row["book_number"],
                        book_title=row["title_te"],
                        chunk_index=int(row["chunk_index"]),
                        heading=row["heading"],
                        page_label=row["page_label"],
                        content=row["content"],
                        score=sim_score,
                    )
        out = list(merged.values())
        out.sort(key=lambda c: c.score, reverse=True)
        return out
    except Exception:
        return fts_candidates


def retrieve_diverse_chunks(
    conn: sqlite3.Connection,
    question: str,
    settings: Settings,
    top_k: int = 12,
    max_per_book: int = 2,
    use_gemini_expand: bool = True,
) -> list[RetrievedChunk]:
    """Retrieve relevant passages spread across multiple books using FTS5 + semantic vectors."""
    terms = _clean_terms(question)
    extra_tel = _expand_query_terms(question, settings) if use_gemini_expand else []
    all_terms = list(dict.fromkeys(terms + extra_tel))
    expanded_query = f"{question} {' '.join(extra_tel)}".strip()

    fts_hits = _fts_search(conn, all_terms, limit=90)
    ranked = _vector_rerank_or_search(conn, expanded_query, settings, fts_hits, limit=45)

    selected: list[RetrievedChunk] = []
    per_book: dict[int, int] = {}
    for ch in ranked:
        cnt = per_book.get(ch.book_id, 0)
        if cnt >= max_per_book:
            continue
        per_book[ch.book_id] = cnt + 1
        selected.append(ch)
        if len(selected) >= top_k:
            break

    return selected


def _make_excerpt(text: str, max_len: int = 240) -> str:
    clean = " ".join(text.split())
    return clean if len(clean) <= max_len else clean[: max_len - 1].rstrip() + "…"


_FOLLOWUP_MARKERS = (
    "ఉదాహరణ", "సరళంగా", "ఇంకా", "వివరంగా", "దీనికి", "దానికి",
    "దీని", "దాని", "అది", "ఇది", "example", "simple", "more", "explain", "detail",
)


def _extract_json_object(raw_text: str) -> dict[str, Any]:
    """Parse JSON safely even if a model wraps output in markdown fences."""
    cleaned = (raw_text or "").strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
        cleaned = re.sub(r"\s*```$", "", cleaned)
    try:
        obj = json.loads(cleaned)
        return obj if isinstance(obj, dict) else {}
    except Exception:
        m = re.search(r"\{.*\}", cleaned, flags=re.S)
        if m:
            obj = json.loads(m.group(0))
            return obj if isinstance(obj, dict) else {}
        raise


def _ask_with_sarvam_chat(
    prompt: str,
    chunks: list[RetrievedChunk],
    sarvam_key: str,
) -> AskResponse:
    """Answer grounded Telugu question using Sarvam AI sarvam-105b (~1.5s native Telugu)."""
    schema_hint = (
        "మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై నిపుణుడైన AI గురువు. "
        "యూజర్ ఇచ్చిన [REF N] భాగాలను మాత్రమే ఆధారం చేసుకుని పూర్తి, స్పష్టమైన తెలుగు సమాధానాన్ని JSON ఆబ్జెక్ట్‌గా మాత్రమే ఇవ్వండి. "
        "JSON కీలు: answer_telugu (పూర్తి వివరణాత్మక తెలుగు సమాధానం), "
        "spoken_reply (markdown లేకుండా బిగ్గరగా చదవడానికి సహజ తెలుగు వాక్యాలు), "
        "selected_refs (ఆధారమైన రిఫరెన్స్‌ల జాబితా — ప్రతి దాంట్లో integer ref_index మరియు ఆ భాగంలోని అసలు తెలుగు quote)."
    )
    with httpx.Client(timeout=25.0) as client:
        res = client.post(
            "https://api.sarvam.ai/v1/chat/completions",
            headers={
                "api-subscription-key": sarvam_key,
                "Content-Type": "application/json",
            },
            json={
                "model": "sarvam-105b",
                "temperature": 0.2,
                "max_tokens": 1400,
                "response_format": {"type": "json_object"},
                "messages": [
                    {"role": "system", "content": schema_hint},
                    {"role": "user", "content": prompt},
                ],
            },
        )
        if res.status_code >= 400:
            raise RuntimeError(f"Sarvam Chat HTTP {res.status_code}: {res.text[:160]}")
        data = res.json()

    content = data["choices"][0]["message"]["content"]
    parsed = _extract_json_object(content)
    answer_te = str(parsed.get("answer_telugu") or "").strip()
    spoken = str(parsed.get("spoken_reply") or answer_te).strip()
    if len(answer_te) < 12 or answer_te.strip(".… ") == "":
        raise ValueError("Empty or placeholder Sarvam Telugu answer")

    refs_out: list[ReferenceOut] = []
    seen_keys: set[tuple[int, int]] = set()
    for pick in parsed.get("selected_refs") or []:
        if not isinstance(pick, dict):
            continue
        idx = pick.get("ref_index")
        if isinstance(idx, int) and 0 <= idx < len(chunks):
            ch = chunks[idx]
            key = (ch.book_id, ch.chunk_index)
            if key in seen_keys:
                continue
            seen_keys.add(key)
            refs_out.append(
                ReferenceOut(
                    book_id=ch.book_id,
                    book_number=ch.book_number,
                    book_title=ch.book_title,
                    chunk_index=ch.chunk_index,
                    heading=ch.heading,
                    page_label=ch.page_label,
                    excerpt=str(pick.get("quote") or "").strip() or _make_excerpt(ch.content),
                )
            )
    if not refs_out:
        refs_out = [
            ReferenceOut(
                book_id=c.book_id,
                book_number=c.book_number,
                book_title=c.book_title,
                chunk_index=c.chunk_index,
                heading=c.heading,
                page_label=c.page_label,
                excerpt=_make_excerpt(c.content),
            )
            for c in chunks[:5]
        ]
    return AskResponse(
        answer_telugu=answer_te,
        spoken_reply=spoken,
        references=refs_out,
        used_gemini=True,
    )


def answer_question(
    conn: sqlite3.Connection,
    question: str,
    settings: Settings,
    top_k: int = 12,
    history: list[dict[str, str]] | None = None,
    ai_provider: str = "auto",
    sarvam_api_key: str = "",
) -> AskResponse:
    """Answer user's devotional question with book references, follow-up memory, Sarvam/Gemini AI, or Read-Aloud mode."""
    read_match = detect_read_book_intent(conn, question)
    if read_match:
        bid, btitle = read_match
        return AskResponse(
            answer_telugu=f"సరే, '{btitle}' గ్రంథాన్ని ఇప్పుడే తెరిచి బిగ్గరగా చదువుతున్నాను.",
            spoken_reply=f"{btitle} పుస్తకాన్ని చదివి వినిపిస్తున్నాను.",
            intent="read_book",
            read_book_id=bid,
            read_book_title=btitle,
            read_start_chunk=0,
            references=[],
            used_gemini=False,
        )

    safe_hist = [h for h in (history or [])[-4:] if isinstance(h, dict) and h.get("text")][-4:]
    search_query = question
    if safe_hist:
        q_low = question.lower()
        is_followup = len(_clean_terms(question)) <= 3 or any(m in q_low for m in _FOLLOWUP_MARKERS)
        if is_followup:
            prev_user = " ".join(str(h.get("text", ""))[:120] for h in safe_hist if h.get("role") == "user")[-180:]
            if prev_user:
                search_query = f"{prev_user} {question}".strip()

    sar_key = (sarvam_api_key or "").strip() or settings.sarvam_api_key
    prov = (ai_provider or "auto").lower().strip()
    can_sarvam = bool(sar_key) and prov in ("auto", "sarvam")
    can_gemini = settings.has_gemini_key and prov in ("auto", "gemini")

    # Skip slow Gemini query-expansion call when fast Sarvam is answering (unless question has no Telugu terms)
    has_telugu = any("\u0c00" <= ch <= "\u0c7f" for ch in search_query)
    should_expand = can_gemini and not (can_sarvam and has_telugu)
    chunks = retrieve_diverse_chunks(conn, search_query, settings, top_k=top_k, use_gemini_expand=should_expand)
    if not chunks:
        return AskResponse(
            answer_telugu="క్షమించండి, ఈ ప్రశ్నకు సంబంధించిన సమాచారం ప్రస్తుతం ఉన్న గ్రంథాలలో కనుగొనబడలేదు. దయచేసి వేరే తెలుగు పదాలతో ప్రయత్నించండి.",
            spoken_reply="ఈ ప్రశ్నకు సంబంధించిన సమాచారం ప్రస్తుత గ్రంథాలలో దొరకలేదు. దయచేసి వేరే పదాలతో అడగండి.",
            references=[],
            used_gemini=False,
        )

    # Fallback when neither Sarvam nor Gemini API key is configured
    if not can_sarvam and not can_gemini:
        refs = [
            ReferenceOut(
                book_id=c.book_id,
                book_number=c.book_number,
                book_title=c.book_title,
                chunk_index=c.chunk_index,
                heading=c.heading,
                page_label=c.page_label,
                excerpt=_make_excerpt(c.content),
            )
            for c in chunks[:8]
        ]
        titles = ", ".join(dict.fromkeys(r.book_title for r in refs[:4]))
        msg = (
            f"ఈ అంశానికి సంబంధించి {len(refs)} రిఫరెన్సులు ({titles} మొదలైనవి) కనుగొనబడ్డాయి. "
            "పూర్తి AI విశ్లేషణ కోసం ⚙ సెట్టింగ్‌లలో Sarvam AI Key లేదా Gemini API Key ఇవ్వండి. క్రింది రిఫరెన్సుల నుండి సంబంధిత భాగాలను చూడవచ్చు."
        )
        return AskResponse(
            answer_telugu=msg,
            spoken_reply=f"ఈ అంశానికి సంబంధించి {len(refs)} పుస్తక రిఫరెన్సులు దొరికాయి. మొదటిది {refs[0].book_title} గ్రంథంలో ఉంది.",
            references=refs,
            used_gemini=False,
        )

    # Build grounded context block for Gemini
    context_lines = []
    for idx, ch in enumerate(chunks):
        loc = f"{ch.book_title} | {ch.heading}"
        if ch.page_label:
            loc += f" | {ch.page_label}"
        context_lines.append(f"[REF {idx}] ({loc})\n{ch.content}")
    context_blob = "\n\n---\n\n".join(context_lines)

    hist_block = ""
    if safe_hist:
        hist_lines = []
        for h in safe_hist:
            who = "యూజర్" if h.get("role") == "user" else "AI"
            hist_lines.append(f"{who}: {str(h.get('text', ''))[:260]}")
        hist_block = "మునుపటి సంభాషణ:\n" + "\n".join(hist_lines) + "\n\n"

    prompt = (
        "మీరు త్రైత సిద్ధాంత తెలుగు ఆధ్యాత్మిక గ్రంథాలపై లోతైన అవగాహన ఉన్న సహాయక AI గురువు.\n"
        "నియమాలు:\n"
        "1. కేవలం క్రింద ఇచ్చిన [REF N] గ్రంథ భాగాల ఆధారంగానే ఖచ్చితమైన, స్పష్టమైన తెలుగు సమాధానం (answer_telugu) ఇవ్వండి.\n"
        "2. బయటి ఊహలు కలపకండి. సమాధానం ఈ గ్రంథాలలో లేకపోతే లేదని నిజాయితీగా చెప్పండి.\n"
        "3. spoken_reply లో markdown (*, #, బ్రాకెట్లు, [REF 0]) లేకుండా సహజమైన తెలుగు వాక్యాలు ఇవ్వండి.\n"
        "4. selected_refs లో సమాధానానికి ఆధారమైన REF సంఖ్యలను (ref_index) మరియు ఆ భాగంలోని చిన్న తెలుగు వాక్యాన్ని (quote) ఇవ్వండి.\n"
        "5. మునుపటి సంభాషణ ఉంటే దానికి అనుగుణంగా కొనసాగింపు సమాధానం ఇవ్వండి.\n\n"
        f"{hist_block}"
        f"ప్రశ్న: {question}\n\n"
        f"గ్రంథ భాగాలు:\n{context_blob}"
    )

    # Try Sarvam AI first (~0.5s native Telugu) when configured and allowed
    if can_sarvam:
        try:
            return _ask_with_sarvam_chat(prompt, chunks, sar_key)
        except Exception:
            if not settings.has_gemini_key:
                refs = [
                    ReferenceOut(
                        book_id=c.book_id,
                        book_number=c.book_number,
                        book_title=c.book_title,
                        chunk_index=c.chunk_index,
                        heading=c.heading,
                        page_label=c.page_label,
                        excerpt=_make_excerpt(c.content),
                    )
                    for c in chunks[:6]
                ]
                return AskResponse(
                    answer_telugu="Sarvam AI సర్వీస్‌లో తాత్కాలిక సమస్య. క్రింది గ్రంథ భాగాలలో సంబంధిత సమాచారం ఉంది:",
                    spoken_reply="తాత్కాలిక AI సమస్య వల్ల సరిపోయే పుస్తక రిఫరెన్సులను స్క్రీన్‌పై చూపిస్తున్నాను.",
                    references=refs,
                    used_gemini=False,
                )

    try:
        from google import genai
        from google.genai import types

        client = genai.Client(api_key=settings.gemini_api_key)
        resp = _generate_with_fallback(
            client,
            settings.gemini_model,
            prompt,
            config=types.GenerateContentConfig(
                temperature=0.2,
                response_mime_type="application/json",
                response_schema=_GeminiGroundedOutput,
            ),
        )
        parsed = _GeminiGroundedOutput.model_validate_json(resp.text)

        refs_out: list[ReferenceOut] = []
        seen_keys: set[tuple[int, int]] = set()
        for pick in parsed.selected_refs:
            if 0 <= pick.ref_index < len(chunks):
                ch = chunks[pick.ref_index]
                key = (ch.book_id, ch.chunk_index)
                if key in seen_keys:
                    continue
                seen_keys.add(key)
                refs_out.append(
                    ReferenceOut(
                        book_id=ch.book_id,
                        book_number=ch.book_number,
                        book_title=ch.book_title,
                        chunk_index=ch.chunk_index,
                        heading=ch.heading,
                        page_label=ch.page_label,
                        excerpt=pick.quote.strip() or _make_excerpt(ch.content),
                    )
                )

        if not refs_out:
            refs_out = [
                ReferenceOut(
                    book_id=c.book_id,
                    book_number=c.book_number,
                    book_title=c.book_title,
                    chunk_index=c.chunk_index,
                    heading=c.heading,
                    page_label=c.page_label,
                    excerpt=_make_excerpt(c.content),
                )
                for c in chunks[:5]
            ]

        return AskResponse(
            answer_telugu=parsed.answer_telugu.strip(),
            spoken_reply=parsed.spoken_reply.strip() or parsed.answer_telugu.strip(),
            references=refs_out,
            used_gemini=True,
        )
    except Exception as exc:
        refs = [
            ReferenceOut(
                book_id=c.book_id,
                book_number=c.book_number,
                book_title=c.book_title,
                chunk_index=c.chunk_index,
                heading=c.heading,
                page_label=c.page_label,
                excerpt=_make_excerpt(c.content),
            )
            for c in chunks[:6]
        ]
        return AskResponse(
            answer_telugu=f"AI సర్వీస్‌లో తాత్కాలిక సమస్య ({type(exc).__name__}). కానీ ఈ క్రింది గ్రంథ భాగాలలో సంబంధిత సమాచారం ఉంది:",
            spoken_reply="తాత్కాలిక AI సమస్య వల్ల, సరిపోయే పుస్తక రిఫరెన్సులను స్క్రీన్‌పై చూపిస్తున్నాను.",
            references=refs,
            used_gemini=False,
        )
