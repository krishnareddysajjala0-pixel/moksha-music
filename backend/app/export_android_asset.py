"""Export compact 99-book datasets for Standalone Android (SQLite .db.gz) and Standalone Web (.json.gz)."""

import gzip
import json
from pathlib import Path
import shutil
import sqlite3
import tempfile

from .config import get_settings


def export_android_db(src_db: Path, out_gz: Path) -> tuple[int, int, int]:
    """Create a slim SQLite DB (books + chunks only) and write gzipped asset for Android."""
    if not src_db.exists():
        raise FileNotFoundError(f"Source database not found: {src_db}")

    out_gz.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory() as tmpdir:
        tmp_db = Path(tmpdir) / "granthalu_lite.db"
        sconn = sqlite3.connect(src_db)
        dconn = sqlite3.connect(tmp_db)
        try:
            dconn.executescript(
                """
                CREATE TABLE books (
                    id INTEGER PRIMARY KEY,
                    book_number INTEGER,
                    title_te TEXT NOT NULL,
                    filename TEXT NOT NULL UNIQUE,
                    total_chunks INTEGER NOT NULL,
                    total_chars INTEGER NOT NULL,
                    source_type TEXT NOT NULL
                );
                CREATE TABLE chunks (
                    id INTEGER PRIMARY KEY,
                    book_id INTEGER NOT NULL,
                    chunk_index INTEGER NOT NULL,
                    heading TEXT NOT NULL,
                    page_label TEXT NOT NULL,
                    content TEXT NOT NULL
                );
                CREATE INDEX idx_chunks_book_idx ON chunks(book_id, chunk_index);
                """
            )
            books_rows = sconn.execute(
                "SELECT id, book_number, title_te, filename, total_chunks, total_chars, source_type FROM books ORDER BY id"
            ).fetchall()
            chunks_rows = sconn.execute(
                "SELECT id, book_id, chunk_index, heading, page_label, content FROM chunks ORDER BY id"
            ).fetchall()
            dconn.executemany("INSERT INTO books VALUES (?, ?, ?, ?, ?, ?, ?)", books_rows)
            dconn.executemany("INSERT INTO chunks VALUES (?, ?, ?, ?, ?, ?)", chunks_rows)
            dconn.commit()
            dconn.execute("VACUUM")
        finally:
            dconn.close()
            sconn.close()

        with open(tmp_db, "rb") as f_in, gzip.open(out_gz, "wb", compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)

        return len(books_rows), len(chunks_rows), out_gz.stat().st_size


def export_web_data(src_db: Path, out_gz: Path) -> tuple[int, int, int]:
    """Export all books and chunks into a compact gzipped JSON bundle for Static/Standalone Web."""
    if not src_db.exists():
        raise FileNotFoundError(f"Source database not found: {src_db}")

    out_gz.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(src_db)
    try:
        conn.row_factory = sqlite3.Row
        books = [
            {
                "id": int(r["id"]),
                "book_number": r["book_number"],
                "title_te": r["title_te"],
                "filename": r["filename"],
                "total_chunks": int(r["total_chunks"]),
                "total_chars": int(r["total_chars"]),
                "source_type": r["source_type"],
            }
            for r in conn.execute(
                "SELECT id, book_number, title_te, filename, total_chunks, total_chars, source_type "
                "FROM books ORDER BY COALESCE(book_number, 999999), id"
            )
        ]
        chunks = [
            [int(r["book_id"]), int(r["chunk_index"]), r["heading"], r["page_label"], r["content"]]
            for r in conn.execute(
                "SELECT book_id, chunk_index, heading, page_label, content FROM chunks ORDER BY book_id, chunk_index"
            )
        ]
    finally:
        conn.close()

    raw = json.dumps({"books": books, "chunks": chunks}, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    tmp_gz = out_gz.with_suffix(".gz.tmp")
    with gzip.open(tmp_gz, "wb", compresslevel=9) as f_out:
        f_out.write(raw)
    tmp_gz.replace(out_gz)
    return len(books), len(chunks), out_gz.stat().st_size


if __name__ == "__main__":
    settings = get_settings()
    project_root = Path(__file__).resolve().parent.parent.parent
    android_gz = project_root / "app" / "src" / "main" / "assets" / "granthalu.db.gz"
    web_gz = project_root / "web" / "granthalu" / "granthalu-data.json.gz"

    b_cnt, c_cnt, gz_bytes = export_android_db(settings.db_path, android_gz)
    print(f"Android exported {b_cnt} books, {c_cnt} chunks -> {android_gz} ({gz_bytes / (1024 * 1024):.2f} MB)")

    wb_cnt, wc_cnt, wgz_bytes = export_web_data(settings.db_path, web_gz)
    print(f"Web exported {wb_cnt} books, {wc_cnt} chunks -> {web_gz} ({wgz_bytes / (1024 * 1024):.2f} MB)")
