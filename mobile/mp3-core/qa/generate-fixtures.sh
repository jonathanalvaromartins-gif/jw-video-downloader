#!/bin/sh
set -eu
out="$1";mkdir -p "$out"
ffmpeg -v error -f lavfi -i 'color=c=black:s=64x64:r=5' -f lavfi -i 'sine=frequency=440:sample_rate=44100' -t 2 -c:v libx264 -pix_fmt yuv420p -y "$out/mono.mp4"
ffmpeg -v error -f lavfi -i 'sine=frequency=440:sample_rate=48000' -t 2 -ac 2 -c:a pcm_s16le -y "$out/stereo.wav"
ffmpeg -v error -f lavfi -i 'color=c=black:s=64x64:r=5' -t 2 -c:v libx264 -pix_fmt yuv420p -y "$out/silent.mp4"
