# Moksha Music + త్రైత గ్రంథాలయ AI (Integrated Android & Web App)

ఈ కొత్త ప్రాజెక్ట్ ఫోల్డర్‌లో **Moksha Music** (Cloudflare R2 ఆధ్యాత్మిక/మ్యూజిక్ స్ట్రీమింగ్, ఆఫ్‌లైన్ క్యాష్, EQ, ప్లేలిస్ట్స్) మరియు **త్రైత గ్రంథాలయ AI** (99 తెలుగు గ్రంథాలు, Gemini AI ప్రశ్న-సమాధానాలు + రిఫరెన్సులు, తెలుగు వాయిస్ & బిగ్గరగా చదవడం) రెండింటినీ ఒకే యాప్‌గా కలిపాము.

---

## 1. Web App (`web/` + `backend/`)

* **Online Backend Mode (`start_server.bat`):** `backend/.env` లో మీ `GEMINI_API_KEY` ఉంచి [start_server.bat](start_server.bat) రన్ చేయండి (లేదా `backend` లో `python -m uvicorn app.main:app --host 0.0.0.0 --port 8000`).
* బ్రౌజర్‌లో `http://127.0.0.1:8000/` ఓపెన్ చేస్తే **Moksha Music Web App** కనిపిస్తుంది.
* **Web Standalone Mode (`web/granthalu/granthalu-data.json.gz` — 8.22 MB):** స్టాటిక్ హోస్టింగ్ (ఉదా. Cloudflare Workers `wrangler.jsonc`) లో Python సర్వర్ లేకపోయినా, 99 తెలుగు గ్రంథాల పూర్తి టెక్స్ట్ & ఇండెక్స్ (`web/granthalu/standalone.js`) నేరుగా బ్రౌజర్ లోనే లోడ్ అయ్యి శోధన, పఠనం, వాయిస్ పనిచేస్తాయి; `⚙ సెట్టింగ్‌లు` లో మీ Gemini API Key ఇస్తే బ్రౌజర్ నుండే Gemini AI & Neural TTS కూడా నడుస్తాయి.
* పై బార్‌లోని **`📖 గ్రంథాలు AI`** బటన్ నొక్కగానే మ్యూజిక్ పాజ్ అయి, లోపలే 99 తెలుగు గ్రంథాల AI ప్రశ్నలు, వాయిస్, రిఫరెన్సులు మరియు ఆడియో రీడర్ ఓపెన్ అవుతాయి.

---

## 2. Standalone Android App (`app/`, Package: `com.moksha.music`, `1.1.0` / `versionCode = 3`)

* 99 తెలుగు గ్రంథాలు యాప్ లోపలే (`app/src/main/assets/granthalu.db.gz`, ~10 MB) ఉన్నాయి — PC సర్వర్ లేకపోయినా ఆఫ్‌లైన్ పఠనం, శోధన, ఫోన్ TTS పనిచేస్తాయి.
* **Moksha Music** పై బార్‌లోని **`📖 AI`** బటన్ నొక్కగానే తెలుగు గ్రంథాలయ AI ఓపెన్ అవుతుంది (మ్యూజిక్ ఆటోమేటిక్‌గా పాజ్ అవుతుంది; `←` లేదా ఫోన్ Back బటన్‌తో తిరిగి Moksha Music కి రావచ్చు).
* **API Key & Android App Restriction:**
  * గ్రంథాలు AI స్క్రీన్‌లో పై-కుడి **⚙ సెట్టింగ్‌లు** ఓపెన్ చేసి మీ **Gemini API Key** ఇవ్వండి.
  * Google Cloud Console లో **`Android apps` Restriction** పెట్టాలంటే: Package Name `com.moksha.music` మరియు సెట్టింగ్స్‌లో కనిపించే `SHA-1` (Debug లేదా `moksha-release-key.jks` Release SHA-1) ఇవ్వండి.
