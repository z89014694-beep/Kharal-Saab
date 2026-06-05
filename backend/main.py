import os
import uuid
import shutil
import logging
import asyncio
import subprocess
from typing import Dict, Any
from fastapi import FastAPI, HTTPException, BackgroundTasks
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel
import yt_dlp

# Set up logging
logging.basicConfig(level=logging.INFO, format="%(asctime)s - %(levelname)s - %(message)s")
logger = logging.getLogger("shorts-api")

app = FastAPI(
    title="AI Shorts & Reels Converter API",
    description="A production-ready FastAPI backend for converting long video links to copyright-free 9:16 Shorts",
    version="1.0.0"
)

# Directory configurations
TEMP_DIR = os.path.join(os.getcwd(), "temp_jobs")
os.makedirs(TEMP_DIR, exist_ok=True)

# In-memory database to keep track of tasks/jobs
# In production, this can be swapped with Redis
jobs_db: Dict[str, Dict[str, Any]] = {}

class ConvertRequest(BaseModel):
    video_url: str
    speed_factor: float = 1.02
    mirror: bool = True
    color_grade: bool = True

def run_ffmpeg_process(input_path: str, output_path: str, speed_factor: float, mirror: bool, color_grade: bool, job_id: str):
    """
    Formulates and executes the FFmpeg command safely, updating the job status.
    """
    try:
        jobs_db[job_id]["status"] = "processing"
        jobs_db[job_id]["progress"] = 55
        
        # Build video filter graph (vf)
        # 1. crop to 9:16 aspect ratio: "crop=in_h*9/16:in_h"
        # 2. scale to a standard 1080x1920 (or 720x1280 depending on source)
        filter_video_elements = ["crop=in_h*9/16:in_h", "scale=1080:1920"]
        
        if mirror:
            filter_video_elements.append("hflip")
            
        if color_grade:
            # eq filter: contrast 1.10, brightness 0.03, saturation 1.12 to give a vibrant, distinct pop
            filter_video_elements.append("eq=contrast=1.10:brightness=0.03:saturation=1.12")
            
        # Real-time Speed variation filter (speed_factor e.g. 1.02)
        if speed_factor != 1.0:
            filter_video_elements.append(f"setpts=PTS/{speed_factor}")
            
        vf_string = ",".join(filter_video_elements)
        
        # Build audio filter (af)
        # Speeding up audio requires changing both the pitch and rate (asetrate) 
        # and then matching output rate, or using atempo filter.
        # Direct speedup at same pitch: "atempo=1.02"
        # Combined pitch & rate shift (making it copyright-algorithm safe):
        # "asetrate=44100*1.02,atempo=1/1.02" or just "atempo=1.02"
        filter_audio_elements = []
        if speed_factor != 1.0:
            # We speed up the sample rate (which raises pitch and speed)
            target_sample_rate = int(44100 * speed_factor)
            # This adjusts the speed and pitch simultaneously making the voice slightly different (safer for algorithmic matching)
            filter_audio_elements.append(f"asetrate={target_sample_rate}")
            filter_audio_elements.append("aresample=44100")
        else:
            filter_audio_elements.append("aresample=44100")
            
        af_string = ",".join(filter_audio_elements)
        
        cmd = [
            "ffmpeg",
            "-y",  # Overwrite existing files
            "-i", input_path,
            "-vf", vf_string,
            "-af", af_string,
            "-c:v", "libx264",
            "-preset", "veryfast",  # Efficient rendering on free tier servers
            "-crf", "24",           # High-quality target size compression
            "-c:a", "aac",
            "-b:a", "128k",
            output_path
        ]
        
        logger.info(f"Executing FFmpeg task [{job_id}]: {' '.join(cmd)}")
        
        # Run subprocess setting timeouts to prevent hanging threads
        process = subprocess.run(
            cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            timeout=300  # 5 minute timeout limit
        )
        
        if process.returncode != 0:
            err_msg = f"FFmpeg failed with code {process.returncode}. Error: {process.stderr}"
            logger.error(err_msg)
            jobs_db[job_id]["status"] = "failed"
            jobs_db[job_id]["error"] = err_msg
            return
            
        jobs_db[job_id]["status"] = "completed"
        jobs_db[job_id]["progress"] = 100
        logger.info(f"FFmpeg processing successfully finished for job [{job_id}]")
        
    except Exception as e:
        logger.exception(f"Unexpected error in FFmpeg processing for job [{job_id}]")
        jobs_db[job_id]["status"] = "failed"
        jobs_db[job_id]["error"] = str(e)


def process_video_task(job_id: str, video_url: str, speed_factor: float, mirror: bool, color_grade: bool):
    """
    Sub-thread/background task runner that downloads video via yt-dlp, compiles it,
    then triggers FFmpeg modifications.
    """
    job_dir = os.path.join(TEMP_DIR, job_id)
    os.makedirs(job_dir, exist_ok=True)
    
    input_file = os.path.join(job_dir, "input_raw.mp4")
    output_file = os.path.join(job_dir, "shorts_output.mp4")
    
    try:
        # Step 1: Downloading
        jobs_db[job_id]["status"] = "downloading"
        jobs_db[job_id]["progress"] = 10
        logger.info(f"Starting downloader for url={video_url} [Job ID: {job_id}]")
        
        # Custom progress hook in yt-dlp to update background server progress
        def progress_hook(d):
            if d['status'] == 'downloading':
                total = d.get('total_bytes') or d.get('total_bytes_estimate') or 1
                downloaded = d.get('downloaded_bytes', 0)
                pct = int((downloaded / total) * 40) + 10  # Scale download to 10%-50% progress range
                jobs_db[job_id]["progress"] = min(pct, 50)
                logger.debug(f"Job [{job_id}] download progress: {pct}%")
        
        ydl_opts = {
            'format': 'mp4[height<=720]/best[ext=mp4]',  # Limit to 720p or less on free tier to process fast
            'outtmpl': input_file,
            'progress_hooks': [progress_hook],
            'quiet': True,
            'no_warnings': True,
        }
        
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            # Extract video info and execute download
            info = ydl.extract_info(video_url, download=True)
            jobs_db[job_id]["title"] = info.get("title", f"Shorts_{job_id[:8]}")
            jobs_db[job_id]["duration"] = info.get("duration", 0)
            jobs_db[job_id]["thumbnail"] = info.get("thumbnail", "")
            
        logger.info(f"Download complete: {input_file}")
        jobs_db[job_id]["progress"] = 50
        
        # Step 2: Feed downloaded file into FFmpeg processor
        run_ffmpeg_process(input_file, output_file, speed_factor, mirror, color_grade, job_id)
        
    except Exception as e:
        logger.exception(f"Processing failed in background runner for job [{job_id}]")
        jobs_db[job_id]["status"] = "failed"
        jobs_db[job_id]["error"] = f"Download or extraction exception: {str(e)}"


@app.get("/")
def read_root():
    return {
        "status": "online",
        "api_name": "AI Shorts & Reels Converter",
        "author": "Expert Full-Stack Mobile Team",
        "supported_sources": ["YouTube", "Facebook", "Instagram", "TikTok", "Vimeo"]
    }


@app.post("/convert")
def convert_video(request: ConvertRequest, background_tasks: BackgroundTasks):
    """
    Submits a new video conversion task and returns an tracking jobId immediately.
    """
    job_id = str(uuid.uuid4())
    logger.info(f"Received conversion request for url: {request.video_url} -> assigned ID: {job_id}")
    
    jobs_db[job_id] = {
        "id": job_id,
        "status": "queued",
        "progress": 0,
        "title": "Loading details...",
        "duration": 0,
        "thumbnail": "",
        "download_url": f"/download/{job_id}",
        "error": None
    }
    
    # Submit job to FastAPI BackgroundTask system
    background_tasks.add_task(
        process_video_task,
        job_id,
        request.video_url,
        request.speed_factor,
        request.mirror,
        request.color_grade
    )
    
    return jobs_db[job_id]


@app.get("/status/{job_id}")
def get_status(job_id: str):
    """
    Retrieve current processing status and progress percent for a specific job.
    """
    if job_id not in jobs_db:
        raise HTTPException(status_code=404, detail="Job registration ID not found.")
    return jobs_db[job_id]


@app.get("/download/{job_id}")
def download_output_file(job_id: str):
    """
    Download the finalized processed vertical format mp4 file once status checks complete.
    """
    if job_id not in jobs_db:
        raise HTTPException(status_code=404, detail="Job identification ID not found.")
        
    job_data = jobs_db[job_id]
    if job_data["status"] != "completed":
        raise HTTPException(status_code=400, detail=f"File is not ready. Current status: {job_data['status']}")
        
    output_path = os.path.join(TEMP_DIR, job_id, "shorts_output.mp4")
    if not os.path.exists(output_path):
        raise HTTPException(status_code=500, detail="The converted output file is missing on storage.")
        
    safe_filename = "".join(x for x in job_data.get("title", "shorts") if x.isalnum() or x in (' ', '_', '-')).strip()
    safe_filename = (safe_filename[:50] + "_CopyrightFree.mp4") if safe_filename else "CopyrightFree_Shorts.mp4"
    
    return FileResponse(
        path=output_path,
        media_type="video/mp4",
        filename=safe_filename
    )


@app.delete("/cleanup/{job_id}")
def cleanup_temp_folder(job_id: str):
    """
    Allows mobile clients to request file cleanup on server side to save storage space.
    """
    if job_id in jobs_db:
        job_dir = os.path.join(TEMP_DIR, job_id)
        if os.path.exists(job_dir):
            shutil.rmtree(job_dir)
            logger.info(f"Cleaned up directory storage for job_id: {job_id}")
        del jobs_db[job_id]
        return {"status": "success", "message": "Storage cleaned up successfully."}
    raise HTTPException(status_code=404, detail="Job ID was not found or already deleted.")
