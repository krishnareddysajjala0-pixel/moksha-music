"""Integration tests for Telugu book ingestion, FTS5 trigram search, Q&A fallback, and upload."""

import gzip
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from app.ingest import ingest_directory
from app.main import app
from app.text_processing import split_into_chunks


class BackendTestCase(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls._tmpdir = tempfile.TemporaryDirectory()
        tmp = Path(cls._tmpdir.name)
        cls.src_dir = tmp / "books"
        cls.src_dir.mkdir()

        (cls.src_dir / "01_ప్రబోధ.txt").write_text(
            "ప్రబోధ.\n\nమొదటి అధ్యాయము\n\n"
            "జీవాత్మ అనగా దేవుని చేత సృష్టింపబడిన శక్తి. ఆత్మ మరియు పరమాత్మ మధ్య భేదము తెలిసినవాడే జ్ఞాని.\n\n"
            "కర్మ ఫలము అనుభవించునది జీవాత్మయే.",
            encoding="utf-8",
        )
        (cls.src_dir / "02_త్రైత_సిద్ధాంతము.txt").write_text(
            "త్రైత సిద్ధాంతము.\n\nరెండవ భాగము\n\n"
            "త్రైత సిద్ధాంతము ప్రకారము ఆత్మ, జీవాత్మ, పరమాత్మ అను మూడు పదార్థములు వేరువేరుగా ఉండును.",
            encoding="utf-8",
        )

        cls.db_path = tmp / "test.db"
        os.environ["GRANTHALU_DIR"] = str(cls.src_dir)
        os.environ["DB_PATH"] = str(cls.db_path)
        os.environ["GEMINI_API_KEY"] = ""
        ingest_directory(cls.src_dir, cls.db_path)
        cls.client = TestClient(app)

    @classmethod
    def tearDownClass(cls) -> None:
        cls.client.close()
        cls._tmpdir.cleanup()

    def test_health_and_books_listing(self) -> None:
        r = self.client.get("/api/health")
        self.assertEqual(r.status_code, 200)
        data = r.json()
        self.assertEqual(data["books_count"], 2)
        self.assertGreaterEqual(data["chunks_count"], 2)
        self.assertGreaterEqual(data["embeddings_count"], 2)

        books = self.client.get("/api/books").json()["books"]
        self.assertEqual(len(books), 2)
        self.assertEqual(books[0]["title_te"], "ప్రబోధ")

    def test_cross_book_telugu_reference_search(self) -> None:
        r = self.client.post("/api/ask", json={"question": "జీవాత్మ పరమాత్మ తేడా ఏమిటి?"})
        self.assertEqual(r.status_code, 200)
        body = r.json()
        self.assertEqual(body["intent"], "qa")
        titles = {ref["book_title"] for ref in body["references"]}
        self.assertIn("ప్రబోధ", titles)
        self.assertIn("త్రైత సిద్ధాంతము", titles)

    def test_romanized_tanglish_search_finds_telugu(self) -> None:
        r = self.client.post("/api/ask", json={"question": "jeevatma paramatma"})
        self.assertEqual(r.status_code, 200)
        self.assertGreaterEqual(len(r.json()["references"]), 1)

    def test_read_book_voice_intent(self) -> None:
        r = self.client.post("/api/ask", json={"question": "ప్రబోధ పుస్తకం బిగ్గరగా చదివి వినిపించు"})
        self.assertEqual(r.status_code, 200)
        body = r.json()
        self.assertEqual(body["intent"], "read_book")
        self.assertEqual(body["read_book_title"], "ప్రబోధ")

    def test_upload_new_txt_book(self) -> None:
        content = "సుబోధ.\n\nజ్ఞాన మార్గము ద్వారా శాంతి లభించును.".encode("utf-8")
        r = self.client.post(
            "/api/books/upload",
            files={"file": ("03_సుబోధ.txt", content, "text/plain")},
        )
        self.assertEqual(r.status_code, 200)
        self.assertEqual(r.json()["title_te"], "సుబోధ")

    def test_web_app_served(self) -> None:
        r_html = self.client.get("/")
        self.assertEqual(r_html.status_code, 200)
        self.assertIn("Moksha Music", r_html.text)
        self.assertIn("గ్రంథాలు AI", r_html.text)
        self.assertIn("record-btn", r_html.text)
        self.assertIn("vendor/lame.min.js", r_html.text)
        self.assertIn("manifest.json", r_html.text)

        r_mf = self.client.get("/manifest.json")
        self.assertEqual(r_mf.status_code, 200)
        self.assertIn("Moksha", r_mf.json()["name"])

        r_sw = self.client.get("/sw.js")
        self.assertEqual(r_sw.status_code, 200)
        self.assertIn("moksha-granthalu-shell", r_sw.text)

        r_lame = self.client.get("/vendor/lame.min.js")
        self.assertEqual(r_lame.status_code, 200)
        self.assertGreater(len(r_lame.content), 100000)

        r_gran = self.client.get("/granthalu/")
        self.assertEqual(r_gran.status_code, 200)
        self.assertIn("త్రైత గ్రంథాలయ AI", r_gran.text)
        self.assertIn("features.js", r_gran.text)

        r_feat = self.client.get("/granthalu/features.js")
        self.assertEqual(r_feat.status_code, 200)
        self.assertIn("GranthaluFeatures", r_feat.text)

        r_js = self.client.get("/granthalu/app.js")
        self.assertEqual(r_js.status_code, 200)
        r_standalone = self.client.get("/granthalu/standalone.js")
        self.assertEqual(r_standalone.status_code, 200)
        r_css = self.client.get("/granthalu/styles.css")
        self.assertEqual(r_css.status_code, 200)

        r_data = self.client.get("/granthalu/granthalu-data.json.gz")
        self.assertEqual(r_data.status_code, 200)
        raw_bytes = r_data.content
        text = gzip.decompress(raw_bytes).decode("utf-8") if raw_bytes[:2] == b"\x1f\x8b" else raw_bytes.decode("utf-8")
        payload = json.loads(text)
        self.assertEqual(len(payload["books"]), 99)
        self.assertGreaterEqual(len(payload["chunks"]), 15000)
        self.assertEqual(sum(b["total_chunks"] for b in payload["books"]), len(payload["chunks"]))

    def test_no_mid_word_or_virama_splits_across_chunks(self) -> None:
        long_para = " ".join(
            [f"ఒకే యజ్ఞమును ఎన్ని పేర్లయినా పెట్టి చేయవచ్చుననీ వాక్యము {i}." for i in range(45)]
        )
        chunks = split_into_chunks("యజ్ఞములు.\n\n" + long_para, "యజ్ఞములు")
        self.assertGreaterEqual(len(chunks), 2)
        dangling_telugu_marks = set("\u0c01\u0c02\u0c03\u0c3e\u0c3f\u0c40\u0c41\u0c42\u0c43\u0c44\u0c46\u0c47\u0c48\u0c4a\u0c4b\u0c4c\u0c4d\u0c55\u0c56\u0c62\u0c63")
        for idx, ch in enumerate(chunks):
            self.assertNotIn(ch.content[0], dangling_telugu_marks, f"Chunk {idx} starts with broken Telugu mark")
            if idx > 0:
                prev_tail = chunks[idx - 1].content[-60:]
                self.assertFalse(ch.content.startswith(prev_tail), f"Chunk {idx} duplicated tail of previous chunk")

    def test_daily_wisdom_and_followup_history(self) -> None:
        r_dw = self.client.get("/api/daily-wisdom")
        if r_dw.status_code == 200:
            body = r_dw.json()
            self.assertIn("quote", body)
            self.assertIn("book_title", body)
            self.assertIn("book_id", body)
        else:
            # Tiny synthetic unit-test DB may have chunks <180 chars
            self.assertEqual(r_dw.status_code, 404)

        r_hist = self.client.post(
            "/api/ask",
            json={
                "question": "సరళంగా ఉదాహరణ చెప్పు",
                "history": [{"role": "user", "text": "జీవాత్మ పరమాత్మ తేడా ఏమిటి?"}],
            },
        )
        self.assertEqual(r_hist.status_code, 200)
        self.assertGreaterEqual(len(r_hist.json()["references"]), 1)

    def test_tts_and_stt_endpoints(self) -> None:
        with patch("app.main.synthesize_telugu_speech", return_value=(b"RIFFdemoWAVE", "audio/wav")):
            r = self.client.post("/api/tts", json={"text": "నమస్కారం", "voice_name": "Kore", "engine": "gemini"})
            self.assertEqual(r.status_code, 200)
            self.assertEqual(r.headers["content-type"], "audio/wav")
            self.assertEqual(r.content, b"RIFFdemoWAVE")

        with patch("app.main.synthesize_telugu_speech", return_value=(b"ID3demoMP3", "audio/mpeg")) as mock_tts:
            r_edge = self.client.post(
                "/api/tts",
                json={"text": "నమస్కారం", "voice_name": "te-IN-MohanNeural", "engine": "edge"},
            )
            self.assertEqual(r_edge.status_code, 200)
            self.assertEqual(r_edge.headers["content-type"], "audio/mpeg")
            self.assertEqual(mock_tts.call_args.kwargs["engine"], "edge")

        with patch("app.main.synthesize_telugu_speech", return_value=(b"RIFFsarvam", "audio/wav")) as mock_sarvam:
            r_sar = self.client.post(
                "/api/tts",
                json={"text": "నమస్కారం", "voice_name": "priya", "engine": "sarvam"},
                headers={"X-Sarvam-Key": "dummy-test-key"},
            )
            self.assertEqual(r_sar.status_code, 200)
            self.assertEqual(mock_sarvam.call_args.kwargs["engine"], "sarvam")
            self.assertEqual(mock_sarvam.call_args.kwargs["sarvam_api_key"], "dummy-test-key")

        r_stt = self.client.post(
            "/api/stt",
            files={"audio": ("q.webm", b"", "audio/webm")},
        )
        self.assertEqual(r_stt.status_code, 400)


if __name__ == "__main__":
    unittest.main()
