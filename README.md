# DrainSense AI – upgraded project (LED not included)

This package keeps the original ESP32-S3 + MQ-4 + MQ-135 firmware concept and upgrades the Java backend and web dashboard with SQLite history, summary statistics, CSV export, and simple trend direction.

## Important measurement note
The firmware sends 12-bit raw ADC values (0–4095). The dashboard labels them as raw ADC, not PPM. MQ-4 and MQ-135 are cross-sensitive and require proper reference-gas calibration before any concentration claim. Trend direction is a simple estimate from stored readings, not machine-learning prediction or a safety assessment. Do not take this prototype into drains, septic tanks, or confined spaces; it is not certified gas-safety equipment.

## Project contents
- `src/main/java/Main.java` – Java HTTP API and SQLite storage.
- `pom.xml` – SQLite JDBC dependency and executable-jar build.
- `docs/index.html` – dashboard (GitHub Pages and backend root page).
- `firmware/DrainSense/DrainSense.ino` – ESP32 firmware from the supplied project.
- `firmware/DrainSense/secrets.example.h` – configuration template. Never publish your real `secrets.h`.
- `Dockerfile` – Render/Docker build.

## A. Open in Eclipse
1. Extract this ZIP to a normal folder, e.g. `Desktop/DrainSense-AI-Complete`.
2. Open Eclipse → **File → Import → Maven → Existing Maven Projects**.
3. Browse to the extracted `DrainSense-AI-Complete` folder. Select the `pom.xml` project → Finish.
4. If Eclipse asks, allow Maven to download dependencies. Internet is required once for `sqlite-jdbc`.
5. Right-click project → **Maven → Update Project** → OK.
6. To run locally, open `src/main/java/Main.java`, right-click → Run As → Java Application. If Eclipse reports missing SQLite driver before Maven refresh, repeat Update Project.
7. The local database is created automatically at `data/drainsense.db` beside the project when the Java app starts. Local dashboard/API: `http://localhost:8081`.
8. Stop the app with the red Terminate button. Do not delete `data/drainsense.db` if you want to keep the records.

## B. Point the web dashboard to Render
1. Open `docs/index.html`.
2. Find `const API_BASE = "https://REPLACE-WITH-YOUR-RENDER-SERVICE.onrender.com";`.
3. Replace only the example host with your actual Render service base URL, without `/api/data` and without a trailing slash.
4. Save and push the updated `docs/index.html` to GitHub. In GitHub → Settings → Pages choose **Deploy from a branch**, branch `main`, folder `/docs`.
5. The dashboard uses `/api/data`, `/api/history`, `/api/summary`, and `/api/export.csv` on the configured API host.

## C. Render deployment (Docker)
1. Push the contents of this project folder to your GitHub repository (keep the top-level `Dockerfile`, `pom.xml`, `src`, and `docs`).
2. In Render create/update a Web Service connected to that repository; Runtime: Docker; Dockerfile path: `./Dockerfile`.
3. Add environment variable `DEVICE_TOKEN` with a long random private value. Use the exact same value in your local `secrets.h`. Do not put the token in GitHub or `docs/index.html`.
4. Add a **Persistent Disk** to the Render service, mount path `/var/data`, and set `DB_PATH=/var/data/drainsense.db`. Without a persistent disk, SQLite data may be lost when the service is replaced/redeployed. Persistent disks may require a paid Render plan.
5. Set health check path `/health`; deploy. After deploy, use the Render service URL in `docs/index.html` as described above.

## D. ESP32 configuration
1. In Arduino IDE open `firmware/DrainSense/DrainSense.ino`.
2. In the same sketch folder, make a copy of `secrets.example.h` named exactly `secrets.h`.
3. Enter your Wi-Fi name/password, a private AP password, your Render URL ending in `/api/data`, the same `DEVICE_TOKEN`, and the trusted root CA certificate required by your host.
4. Keep TLS certificate verification enabled. Do not use an empty/disabled certificate for a public cloud deployment.
5. Confirm the MQ analog outputs are electrically safe for ESP32 inputs (ESP32 GPIO is not 5V tolerant); use an appropriate voltage divider/conditioning circuit. The LED feature is intentionally not included in this package.
6. Upload firmware. The ESP32 must have internet access to send data to Render. The server stores every accepted reading in SQLite.

## E. Laptop copy of the records
- If the Java backend is run locally and the ESP32 is configured to send to the laptop's reachable API, readings are stored in the laptop's `data/drainsense.db`.
- If the ESP32 sends to Render, records are stored in Render's SQLite database on the configured persistent disk. From the dashboard choose **Export CSV** to download a copy to the laptop. The cloud database is not automatically copied to the laptop; CSV export is the included transfer method.

## API
- `GET /api/data` – latest reading + live status
- `POST /api/data` – authenticated ESP32 upload (`Authorization: Bearer <DEVICE_TOKEN>`)
- `GET /api/history` – latest 200 stored records
- `GET /api/summary` – record count and averages
- `GET /api/export.csv` – download all stored records
- `GET /health` – health check

## Current threshold behaviour
Firmware/server compatibility retains the existing raw ADC threshold of 2000 for the prototype. Treat it only as a configurable demo threshold, not a toxic-gas exposure limit. No actual PPM conversion or ML model is included.
