# MY STOCK BOOK — FastAPI + PostgreSQL Backend

Free-tier deployment guide:
1. Create a free PostgreSQL database on **Neon** (`https://neon.tech`) and copy its `postgresql+psycopg://...?sslmode=require` connection string.
2. Deploy this `/backend` folder as a Web Service on **Render** (`https://render.com`) using the included `Dockerfile`.
3. Set environment variables in Render from `.env.example`:
   - `DATABASE_URL`
   - `JWT_SECRET_KEY`
   - `ALLOWED_ORIGINS`
4. Open MY STOCK BOOK on Android → **Settings → FastAPI Server URL**, paste your `https://<your-service>.onrender.com` URL, and tap **Test Connection**.

Local dev:
```bash
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```
On Android emulator, point Server URL to `http://10.0.2.2:8000`.
