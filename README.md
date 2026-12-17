# Moksha Music (Standalone Android & Web App)

ఈ ప్రాజెక్ట్ ఫోల్డర్‌లో **Moksha Music** ప్రత్యేక (Standalone) ఆధ్యాత్మిక/సంగీత ప్లేయర్ యాప్ (Cloudflare R2 స్ట్రీమింగ్, ఆఫ్‌లైన్ డౌన్‌లోడ్లు, EQ, ప్లేలిస్ట్స్, స్లీప్ టైమర్, మరియు సౌండ్ రికార్డర్) ఉంది.

> **త్రైత గ్రంథాలయ AI (99 తెలుగు గ్రంథాలు)** ఇప్పుడు ప్రత్యేక యాప్‌గా విడదీయబడింది:
> [Telugu-Reader GitHub Repository](https://github.com/krishnareddysajjala0-pixel/Telugu-Reader) (`com.thraitha.granthalu`).

---

## 1. Web App (`web/` + `worker.js`)

* Cloudflare Workers (`wrangler.jsonc`) తో నేరుగా హోస్ట్ చేయవచ్చు — `web/index.html` పూర్తి PWA గా పనిచేస్తుంది.
* అంతర్నిర్మిత **MP3 సౌండ్ రికార్డర్** (`web/vendor/lame.min.js`) ద్వారా రికార్డ్ చేసి `.mp3` ఫైల్‌గా సేవ్ చేయవచ్చు.

---

## 2. Standalone Android App (`app/`, Package: `com.moksha.music`, `1.3.0` / `versionCode = 7`)

* **ఆడియో ఫీచర్లు:** Cloudflare R2 ఆన్‌లైన్ స్ట్రీమింగ్, ఫోన్ లోకల్ ఆడియో స్కాన్, ఆఫ్‌లైన్ క్యాష్, ప్లేలిస్ట్స్, EQ మరియు స్లీప్ టైమర్.
* **సౌండ్ రికార్డర్:** యాప్ లోపలే ధ్వనులను రికార్డ్ చేసి `Music/MokshaRecordings` లో సేవ్ & షేర్ చేయవచ్చు (`.m4a` AAC — 64/128/192 kbps).
* **బిల్డ్ కమాండ్:**
  ```powershell
  .\gradlew.bat assembleDebug assembleRelease bundleRelease -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease
  ```
