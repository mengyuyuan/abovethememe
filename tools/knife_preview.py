"""Encode the timestamped, silent Forge client test recording. Requires ffmpeg on PATH."""
from pathlib import Path
import argparse
import subprocess


def encode(folder):
    header, *times = (folder / "knife.frames").read_text(encoding="ascii").splitlines()
    width, height = map(int, header.split())
    stamps = list(map(int, times))
    frame_size = width * height * 4
    raw = folder / "knife.bgra"
    if len(stamps) < 2 or raw.stat().st_size != frame_size * len(stamps):
        raise ValueError("Incomplete capture. Finish the -PweaveMovie client test first.")
    if any(t <= prev for prev, t in zip(stamps, stamps[1:])):
        raise ValueError("Non-increasing capture timestamps.")
    # Skip pauses between brush scenes where the recording queue produced no frames.
    if folder.name == "author":
        times = stamps
        stamps = [times[0]]
        for a, b in zip(times, times[1:]):
            stamps.append(stamps[-1] + (b-a if b-a < 1500 else 33))
    fps = 30
    video = folder / ("author.mp4" if folder.name == "author" else "floating-threads.mp4")
    args = ["ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgra",
            "-s", f"{width}x{height}", "-r", str(fps), "-i", "-", "-an", "-vf", "vflip",
            "-pix_fmt", "yuv420p", "-c:v", "libx264", "-crf", "16", "-preset", "veryfast",
            "-movflags", "+faststart", str(video)]
    # Pick the nearest recorded frame for each output time, preserving real in-game timing.
    with raw.open("rb") as src, subprocess.Popen(args, stdin=subprocess.PIPE) as proc:
        index = 0
        for step in range(round((stamps[-1] - stamps[0]) * fps / 1000) + 1):
            now = stamps[0] + step * 1000 / fps
            while index + 1 < len(stamps) and stamps[index] + stamps[index + 1] <= 2 * now:
                index += 1
            src.seek(index * frame_size)
            proc.stdin.write(src.read(frame_size))
        proc.stdin.close()
        if proc.wait():
            raise subprocess.CalledProcessError(proc.returncode, args)
    print(video)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode_group = parser.add_mutually_exclusive_group()
    mode_group.add_argument("--self", action="store_true", help="encode the -PweaveSelf recording")
    mode_group.add_argument("--graft", action="store_true", help="encode the -PweaveGraft recording")
    mode_group.add_argument("--author", action="store_true", help="encode the -PweaveAuthor recording")
    args = parser.parse_args()
    mode = "author" if args.author else "graft" if args.graft else "self" if args.self else "qa"
    encode(Path(__file__).resolve().parents[1] / "build/knife" / mode)
