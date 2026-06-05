# 📽️ AI Shorts & Reels Converter Python Backend

This is the high-performance, 100% free-tier-friendly Python video processing engine. It leverages `FastAPI` for robust REST routing, `yt-dlp` for parsing video streams at lightning speeds, and `FFmpeg` to intelligently scale, crop, speed up, mirror, and color grade files into high-conversion vertical Shorts/Reels!

## 🚀 One-Click Deployment Guidance

### 1. Hugging Face Spaces (Best for 100% Free FFmpeg Support)
Hugging Face Spaces runs Docker containers and provides full system dependencies with free CPU nodes:
1. Create a **New Space** on Hugging Face.
2. Select **Docker** as the SDK type.
3. Choose the **Blank** template.
4. Upload all files from this `/backend` directory.
5. Create a `Dockerfile` in your Space with the following contents:
```dockerfile
FROM python:3.9-slim

# Install FFmpeg and system dependencies
RUN apt-get update && apt-get install -y ffmpeg curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

# Run on port 7860 (Hugging Face default)
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "7860"]
```

### 2. Render.com Deployment
1. Create a new **Web Service** on Render connected to your git repository.
2. Select **Python** runtime environment.
3. Use the following build & start commands:
   * **Build Command:** `pip install -r backend/requirements.txt`
   * **Start Command:** `python -m uvicorn backend.main:app --host 0.0.0.0 --port $PORT`
4. Render natively provides `ffmpeg` inside standard Linux environments, or you can add the FFmpeg buildpack in settings.

## 💻 Local Execution
To test locally inside your terminal:
1. Make sure you have `ffmpeg` installed on your machine.
   * **Mac:** `brew install ffmpeg`
   * **Ubuntu/Debian:** `sudo apt update && sudo apt install ffmpeg`
   * **Windows:** Use Scoop or download executive binaries from ffmpeg.org
2. Install virtual environment and run uvicorn:
```bash
cd backend
pip install -r requirements.txt
uvicorn main:app --reload --host 127.0.0.1 --port 8000
```
3. Test with Swagger docs at `http://127.0.0.1:8000/docs`.
