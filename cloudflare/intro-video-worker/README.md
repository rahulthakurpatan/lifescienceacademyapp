# Dynamic intro video (Cloudflare R2)

The Android app reads the Firebase Remote Config parameter `intro_video_url`.
When it contains an HTTPS URL, the app streams that video. If the parameter is
empty or remote playback fails, the app plays the bundled `R.raw.intro_video`.

## Storage and delivery design

- R2 bucket: private; do **not** enable public bucket access.
- Object key: `intro/current.mp4`.
- Worker binding: `INTRO_VIDEO_BUCKET` -> the private R2 bucket.
- Worker URL: `https://<worker-name>.<account-subdomain>.workers.dev/intro.mp4`.
- Upload: Cloudflare Dashboard -> R2 -> the intro bucket -> `intro/` -> upload
  the replacement video with the exact name `current.mp4` (overwrite it).
- Delivery: Worker streams from the private bucket and supports HTTP byte ranges
  so Android's VideoView can buffer/seek without downloading the whole file.
- Cache-Control is `no-store`, so replacing the object does not leave a stale
  intro video in the edge cache.

## Worker deployment (one-time)

1. Enable R2 on the Cloudflare account and create a bucket named
   `lsa-intro-video-private` in a suitable location.
2. Create a Worker named `lsa-intro-video-delivery` and paste
   `worker.js` as its module entrypoint.
3. Add an R2 bucket binding:
   - Variable name: `INTRO_VIDEO_BUCKET`
   - Bucket: `lsa-intro-video-private`
4. Keep R2 public access disabled, then deploy the Worker.
5. Upload the current intro video to `intro/current.mp4` in the bucket.
6. Copy the Worker URL ending in `/intro.mp4`.
7. In Firebase Console -> Remote Config, create/update:
   - Parameter: `intro_video_url`
   - Value: the full HTTPS Worker URL
   - Publish the Remote Config template.

## Replacing the video later

Upload a new MP4 to the same R2 object key `intro/current.mp4`, overwriting
the old object. No APK rebuild is required. The app's existing one-hour Remote
Config fetch interval applies to the URL setting; the object itself is served
without caching. The current intro screen loads the video only when the
first-launch intro screen is actually displayed.

Recommended format: MP4, H.264 video, AAC audio, 720p or 1080p, with a
reasonable bitrate for mobile data. Keep the existing bundled video in the APK
as the offline/error fallback.

## Important account prerequisite

R2 is not yet enabled on the connected Cloudflare account. The Cloudflare API
currently returns `Please enable R2 through the Cloudflare Dashboard`.
Enable R2 once in the dashboard before creating the bucket and Worker binding.
No paid subscription or public-bucket setting was enabled by this change.
