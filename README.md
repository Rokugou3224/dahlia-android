# Dahlia 26.0.17.2 — Layers, captions and beat cuts · 23 December 2026

Preview preserves short leading audio gaps and realigns large soundtrack drift.
The playhead clock shows hundredths when paused. Drag the ruler for fine movement. Small nudges stop on release and playhead snapping stays within half a frame.
Landscape keeps controls clear of the camera cutout and visible navigation bars. Hidden navigation bars release their space. The preview background extends behind the camera.
Save a portable backup before updating. Keep the previous APK for reference. Android normally blocks downgrades and uninstalling removes local drafts.

## Start here

- Home → Offline demos opens a new editable project each time. The eight templates share bundled, locally generated video and audio. They need no network access or external project downloads.
- Editor → Layers opens at the playhead. All rows includes empty positions. Drag ≡ to move a whole row, or tap a name to move one asset to an available row. Higher visual rows draw in front. Row 1 sits behind the other visual rows. Main footage and audio stay in their own sections.
- Tap a timeline item, then drag its middle between rows or its edges to trim. Shared rows require non-overlapping timing. Empty positions remain until explicitly removed. A new asset gets its own row. The editor supports 128 visual rows, two video overlays, three image slots, 15 text or caption slots, a sticker and three shape slots. Sticker copies use shape slots. The adjustment applies globally.
- Check several assets in Layers, then tap Selection to group, move, hide, show, duplicate or delete. Grouped timeline moves preserve their offsets. Link a layer to a clip to follow main clip reordering. Close gaps moves independent assets toward the beginning of their own row. Locked, linked and grouped items stay put.
- Tap a layer name for mirroring and effect copy and paste. The Edit panel also mirrors main clips. Artwork supports mask inversion and feathering. Alignment cycles through off, 3, 5 and 10 dp. Enable Alignment guides in Settings.
- Captions accepts UTF-8 SRT and timestamped LRC up to 256 KiB and 3,000 non-overlapping cues. A timed track uses one text slot. Scrub to a cue to edit it. Shift a track in 100 ms steps or drag it. Layers → text name has three style preset slots. A caption track shares one style across its cues.
- Audio → Normalize measures decoded soundtrack RMS and sample peaks. It targets −18 dB RMS with up to 8× gain and limits predicted source peaks to −1 dB before mixing. EQ, other tracks and the final mix can change levels. Beat markers offers Minimal, Full and Hidden independently of snapping.

## Project format

.dah v3 carries manual row count, asset identities, stacking order, groups, clip links, mirrors, caption cues and music boost. Existing v1 and v2 files remain readable. Share projects with these edits using the same build or a compatible reader. The 17.0 export option is blocked when these features cannot be preserved.

## Phone checks

1. In airplane mode open all demos, change a title and open the same demo again. Verify both copies in Projects.
2. In Layer Playground at 2.5 s, move Drag me above and below each video. Compare the preview, cover and exported MP4. Check both video tails. Repeat on a lower-memory device.
3. Leave one empty row between assets, then close and reopen, undo and redo, and round-trip a portable .dah. Try dropping on an occupied row and moving a group past time zero.
4. In Beat Studio check 165 BPM, guides, snapping and normalized music through headphones. In Motion Lab compare frames around 1.5 s. Check Green Screen edges. Compare the three Motion Blur sections. Motion blur remains experimental.
5. Rotate with three-button navigation enabled. Check Studio shortcuts and Classic toolbar labels. Repeat Bloom and keep an eye on heat, memory and recent exits.

## Where to find the changes

- Settings → Appearance → Editor layout offers Classic and Studio, tool labels and a default still duration of 1–30 seconds. Reopen your project to change layouts. New videos keep their own length.
- In Studio, use the shortcuts alongside or below the preview. Select a timeline layer for Edit layer, Animate and Hide. The editor guide and Find can search and star toolbar tools. Tap a keyframe or adjustment value for exact entry.
- Audio → Beat markers offers tempo choices, manual corrections, one, two or four divisions per beat and a downbeat anchor for groups of four. Add loop music to analyze it. Move the playhead to analyze the next 30 seconds. The resulting tempo applies to the whole project. The percentage measures how often the detected pulse lines up with attacks. Half-time is still possible.
- Beat cut creates a new project using the main clips in order. Choose every 1, 2, 4 or 8 markers. Short clips stay short. The original project stays open. Check longer overlays and audio at the end of the copy.
- Settings → Storage shows the size of earlier edits and pending renders. Leaving waits for the latest save. Retry a failed save before closing the app. Interrupted encodes still require restarting.
- Auto blur estimates motion at up to 320 pixels on the longest side during preview and 640 on export. Both modes remain experimental. Check cuts, seeks, static backgrounds and fast action on a real phone.
- Cropped nonlinear curves carry their source intervals as an optional fifth element in the easing array. Use a matching build for full fidelity. The 17.0 copy warns before dropping those intervals. Older 17.1 preset readers can reject these extended presets.
- Diagnostics includes session timing and scrub request latency. No project media is sent to Greenhouse. Review and edit the report before choosing to send.

## Release checks

Run the Android unit tests including RecoveryTest, ContinuityTest and RoadmapTest. Run Bloom at 720p30 and 4K60 where supported for nine passes on the same device, settings and thermal conditions. Investigate median regressions above 5%. Test a long timeline, multiple video and image layers, old projects, gallery retries and process interruption. Compare a frame counter in preview and export to within one frame.

For Play packaging, run ./gradlew :app:bundleRelease and use the registered upload key outside the source tree. Verify application ID, version, signing certificate, notices and device coverage before any upload. Lettered builds stay private.

## Earlier release history

# Dahlia 26.0.17.1 — Reliability and recovery

- Place keyframes on adjacent frames, even on long clips.
- Recover up to three earlier edits and retry failed draft saves.
- Detect tempos from 30 to 300 BPM and keep hand-placed beat markers.
- Retry saving a completed video to the gallery without rendering again.
- Share full-precision projects and presets or export a compatible copy for 17.0.
- Keep motion aligned through speed sections, trims and freeze frames.

Back up important projects as portable .dah files before updating. This version migrates local drafts to new storage. Older releases cannot read the migrated app data.

Known limitation — Beat detection can pick half or double the intended tempo. Use ×2 or ÷2 in Beat markers to correct the grid.

### Editing and recovery

Tap the save status beside the editor guide for Retry save, Save as copy and previous edits. A failed write leaves the latest in-memory edit available for retry while the process lives. After process loss only verified saves are recoverable. Original media must remain accessible. Completed renders pending gallery publication appear on Home. Interrupted encodes restart from the beginning.

Beat markers support ×2 and ÷2 for known tempos. Markers placed or moved by hand survive analysis by default. Existing projects without marker provenance treat old beats as manual. Use Reset manual edits and deleted beats to regenerate them.

### Sharing

Project and preset exports default to version 2. A motion array stores its easing curve, the string `Dahlia-ticks-v2`, then pose arrays with normalized integer times from 0 to 1,000,000,000,000. Version 1 arrays omit the tag and use 0–1000. Both are readable. The 17.0 export option rounds a detached copy and reports collisions before sharing. At merged positions the last pose wins.

# Dahlia 26.0.17.0 — Layers and keyframes

Dahlia is a video editor for Android 10 and newer. This release adds keyframes, editable easing curves and motion presets. Share projects as .dah files and animation presets as .ptl files.

Tap a timeline layer to show its trim handles. Drag an edge to trim, drag the middle to move, or tap again for tools. New images last three seconds. New video overlays play once from the playhead. Existing projects keep their previous timing.

Use Assets to add up to two video overlays and three images. Each video has its own timing, chroma key and animation controls. Multiple video decoders can strain older phones. Motion blur remains experimental and may slow preview.

Audio tools include beat detection and snapping, voice recording, equalization, ducking and volume keyframes. Bloom adds quality options, repeated runs and frame pacing measurements. Recent Android exit reasons stay on the device.

### .dah version 1

A ZIP stream in the following order, with no directory entries or extra files

1. `project.json` encoded as UTF-8, with `format` set to `Dahlia`, integer `version` 1, boolean `portable`, and `project` using the Draft.encode schema. Linked projects also include a private lookup token in `link`.
2. Portable only. Unique source bytes under `media/0`, `media/1`, and so on. Project references use these names in first-use order across clips, image, audio, pip, extra0, extra2 and sound tracks. Linked files use the same names without embedding media.
3. Portable only. Fonts at `fonts/<lowercase SHA-256>` sorted by digest. Layer typeface values reference the digest.

Limits include 2 MiB for project.json, 4096 clips, 8 GiB total uncompressed assets and 12 MiB per font. Import needs free space for extracted assets plus a reserve. No thumbnail is required. Dahlia generates the cover from the imported footage.

## Dahlia 26.0.16.0 — Color and motion

Tap Done in the clip header to save pending edits. Back cancels. In Adjust, RGB opens three independent sliders. Existing channel values remain compatible.

Settings → Appearance → Animations offers Full, Reduced and Off. Full blooms for 850 ms at a fresh home launch. Tap Replay animation to preview. Opening animation is shared with Editing preferences. Android animation settings take precedence. Media loading shows a shimmer, MP4 export spins a flower, and projects, settings and sheets transition into view. These interface settings do not change rendered clips.

Opening animation in Editing preferences controls the flower on fresh launch. Select a main clip and tap Entrance to choose a movement, set its duration and replay the motion. Apply stores it in the draft. Adjust offers 15 color controls including two tone hue sliders. All clips copies the current panel only. Clip → Curve divides the video into editable speed sections using three or five control points.

## 26.0.15.2 — Community and typography

In Text → Fonts, tap Import to preview and apply a .ttf or .otf file up to 12 MiB. Tap Done to save the title. The file is copied into app storage and stays on this device. Removing a font under Settings → Imported fonts hides it from the picker and keeps the copy if a project, undo history or backup still uses it. Keep the original font file before uninstalling or clearing app data.

Settings → Community & support includes the Discord invite, email and GitHub contribution information.

If a saved project is unreadable and a valid backup exists, tap its recovery card to create a separate copy. The damaged save is preserved. This build also fixes clip selection, fade limits and restoring sound after cuts or repeated footage.

Settings → Diagnostics → Session diagnostics tracks process startup, activity creation, home and editor drawing, returns, media browsing, first video frame, music waveform and successful saves. Times use uptime and exclude deep sleep. First draw can precede visible content or animation completion. Measurements stay in memory until cleared or the process ends. Device readings refresh on demand.

Open Settings → Diagnostics → Run benchmark. For comparisons use three runs on a cool phone with the same power settings. Bloom 1 uses a six-second 1280 × 720, 30 fps H.264/AAC test pattern generated with FFmpeg testsrc and sine. The muted preview uses ExoPlayer. Export uses Dahlia’s Media3 composition with a title over the sample. The app removes its temporary MP4 after completion or cancellation.

The report measures rendered frames per second during playback, dropped frames, time to first rendered frame from player creation, export time and size. Three-run mode gives per-metric medians. Peak app memory is the highest process RSS sample taken every 400 ms across the session. Available device RAM is measured at the end. These measurements do not cover app startup, device battery consumption or complex multi-layer projects.

The latest result is stored locally. Review and edit the report before sending it to Greenhouse as a suggestion. You can also use Android sharing or clear the saved result.

## Timeline selection and duration

Tap a clip or hold a layer to highlight it with the current accent color and an outline. Tap the time ruler to clear selection.

Hold the right edge of a title, sticker, image or video overlay and drag past the last main clip. Audio tracks can also extend past the footage, up to the end of their source. The playhead can move through the extra time. Preview and export use a black canvas there, with other layers and audio still active. The plus button stays beside the last main clip.

The project follows the longest timed asset. Shorten or remove that asset to shrink the project. New music loops play at least once. Existing saved loops keep their previous behavior.

## Dahlia 26.0.15.0 — A Wave of Emotion

## Motion and color

Select a main clip and tap **Adjust**. Apply slider edits before opening another tool.

- **Speed** goes up to 50×. Above 8× Dahlia samples preview frames and silences the original clip audio. Separate audio tracks continue playing. Export still decodes the video and may take time.
- **Curve** sets start, middle and end speeds up to 8×. Applying a curve divides the clip into 3–9 editable constant-speed sections. Undo once to restore the clip. Use at least 0.75 seconds of source video and allow at least 80 ms per output section.
- **Freeze** inserts a two-second still at the playhead. Select the still to change its duration. The PNG is stored in app files on this phone. Independent audio and layers retain their timeline positions.
- **Color** adjusts brightness, contrast, saturation, temperature, hue and fade. Apply to one clip or all main clips.
- Pause and pinch the main image to zoom from 1× to 6×. Drag to reframe. **Center main image** restores the original scale and position.

## Navigation and scheduled themes

The editor hides Android navigation controls in portrait and landscape. Swipe inward from the navigation edge to reveal them temporarily. Returning to projects restores normal navigation.

In Settings → Appearance, choose Auto Dark or Auto OLED and tap Apply. Both use Light from 7 AM until 7 PM local time and switch to the selected night theme afterward. System continues to follow Android.

## Light mode fix in 26.0.15.0

The timeline follows the editor theme. The preview retains black bars to preserve the viewing background.

Local Android video editor for Android 10 and newer. Built with Java and AndroidX Media3. The Galaxy S23 FE is the performance target. Device benchmarking is still pending.

## Workspace and media in 26.0.14.0

Open Canvas to set proportions from 1:4 through 4:1. Swap sides, save a ratio or choose a preset. Apply uses the source long edge and rounds to even pixel dimensions. The back arrow returns to projects.

New project and Add clip open the visual picker. Audio imports open a track browser with playback and a waveform of the first 30 seconds. Library access is optional. Use Files or Gallery to pick individual items instead. Revoking library access can make linked media unavailable.

## Text, appearance and feedback in 26.0.13.0

Projects now support 15 text clips. Existing drafts keep their original layer order.

Open the gear on Home to change the theme, accent and glow. Choose System, Light, Dark or OLED, try six presets or mix an RGB color, then tap Apply. The video preview and timeline stay dark.

Use Suggest a feature or Report a bug to send a title, description, report type and app version to the Cloudflare feedback service. Device model and Android version are optional and off by default. No project media is attached. The service uses the request IP for rate limiting. Review reports by refreshing the Greenhouse cloud inbox.

## Typography in 26.0.12.0

Open Text to write a multiline title, or choose Typography and fades on an existing text layer. Tap a tab to close the keyboard and reveal its controls. Done commits the result. Cancel restores the previous title.

- Styles includes Clean, Caption, Petal, Neon and Film, a color palette, size and opacity.
- Fonts includes Nunito (bundled under the SIL Open Font License in app/src/main/res/raw/nunito_license.txt) at two weights and twelve Android font choices. System faces can vary by device.
- Layout adjusts letter and line spacing. Effects includes adjustable outline color and thickness, glow, shadow and caption background.
- Fades sets each end in 50 ms steps up to five seconds. If both fades exceed the clip length they shrink proportionally. While composing, the title stays visible at the chosen opacity. Tap Done and play to see timing.

## Home

Choose **New project** to import footage. Projects shows drafts with a preview from the start of the first clip, duration and edit date. Tap a row to resume or the three dots to rename, duplicate, recover a previous edit when available, or delete it. Exports lists the videos and covers saved through Dahlia that Android makes available to this installation. Tap an export to open it or use its menu to bring up the system share sheet. The sort icon works in either tab. Tap the version for settings, storage details and the quick guide.

## Versions

The public name follows `YY.major.subchange.patch`. This development build uses versionCode 18. Increase that number with each distributed APK.

## Patch 26.0.11.1

- Open **Audio → Restore original sound** if the current video clip is muted or the original mix is at zero. Removing the last aligned extraction made with this build restores its source clip when the original mix is enabled. Older drafts can use the manual control.
- Preview preloads upcoming audio. During continuous playback it adjusts secondary player speed by up to 2.5% to correct drift without repeated seeks. This correction only affects preview.
- **Hear in** and **Hear out** isolate the selected track by default. Clear **Hear this track alone** to include the mix. Manual pause ends isolation.
- Hold the middle of a title, sticker, image or video overlay on the timeline and drag sideways. A layer set to run until the project ends moves its start and keeps following the end. Trim the right edge first to move a fixed-length layer. Locked layers stay put.

## New in 26.0.11.0

The launcher and Home now share a layered pink and lavender dahlia. Android 13 and later can use a monochrome version with themed icons. Pink highlights identify the active tab, selected clip and playhead. The theme affects editor controls only.

## New in 26.0.10.0

- Tap a teal audio clip. Slide inside **Fade in** or **Fade out** to set up to ten seconds in 0.05-second increments. The two fades share the available clip length. **Match fades** copies the longer value to both sides, limited to half the playable length. **Reset fades** clears both. The timeline shows each ramp.
- **Hear in** and **Hear out** play the transition in the mix with up to one extra second of context. Playback returns to the previous playhead when the sample finishes. Pausing manually stops at the current position.
- Jump to either end of the track or duplicate it at the playhead. Copies count toward the four-track limit. Converting looping music to an editable track enables the fade controls.
- **Settings → Preview gestures** now works on empty preview space in both editor layouts. Overlay dragging and resizing take priority. Samsung controls whether the app can open on its cover screen.

## New in 26.0.9.0

- Tap thumbnails in order. Use folders, category tabs and sorting to narrow the list. Tap a selected chip to remove it.
- Use **Audio → Track at playhead**. Drag the middle of a teal clip to move it, or drag either end to shorten or extend it. Zoom in for short clips. A longer song extends the project even without more footage. Convert a repeating loop into a track to trim it. Older drafts try to recover source lengths when reopened.
- Choose **Original filter**, **Music filter**, or tap a teal clip and choose **Filter**. Choose Clean to reset. Bass boost, Voice, Underwater, Telephone and Echo are processed locally for playback and MP4 rendering. Echo ends with the clip. Lower the mix levels if it distorts.
- **Extract current clip** copies the trimmed audio of a normal-speed video to an editable track and mutes the original clip. Undo reverses both changes.
- Optional **Settings → Preview gestures** works inside Dahlia. Double-tap and drag horizontally to scrub, double-tap and drag down to extract the current clip, or triple-tap to split the main track. This does not enable the app on restricted foldable displays. Samsung cover-screen availability and hardware playback still need testing.

## New in 26.0.8.0

- Tap the clock to step one frame on the editing grid. Zoom in to see the zero-based frame number. The grid follows the selected output FPS limit and uses 30 fps on Auto. Source frames may fall between grid lines, especially for variable-rate footage.
- Tap a main clip and choose **Select** to move a group to the start or end, duplicate it after the last selected clip, or delete it. Selection order follows the timeline. One undo restores the group. Other tracks keep their project times.
- **Copy style** applies selected rotation, crop, fade or mute settings from the active clip to checked clips. Playback speed and source trims stay intact.
- Drag overlays to see center lines and a 5% inset guide. Hold an edge for the current length. Tap a layer to hide it from preview and export, or lock it against accidental edits. Tap again to restore it. Audio tracks can be muted without losing their volume.
- Open **Settings** to disable alignment guides and center snapping or turn off ambient glow for black editor surfaces.
- Replacing a missing main-track source reconnects all cuts from that file together. Choose matching media long enough to preserve all trims. Audio and overlay replacements are separate.
- MP4 export warns when estimated temporary and saved file space exceeds available cache volume space. Actual sizes and available space on other volumes may differ.

## Patch 26.0.7.1

Recalculate preview dimensions when video size arrives after the canvas has been measured. Existing drafts need no changes.

## New in 26.0.7.0

Flick the timeline to glide for up to 440 ms. Touch it again to stop. Slow scrubbing, layer drags and pinches stay under direct control. Toggle timeline momentum and the short home entrance animation separately in Settings. Both respect Android's disabled animation setting.

Open a title's style controls to change its typeface, choose from twelve colors, use italics or add a rounded caption background that contrasts with the text. Typeface availability varies by device.

## Make an edit

1. Choose **New project** and select videos, photos or both. The first item sets the frame. Use **Canvas** to change its aspect ratio. Swipe the toolbar to find **Add clip** and **Cover**.
2. Drag the filmstrip under the playhead. Pinch to zoom, tap the ruler to jump, or tap the clock for fine seeking. Hold and drag a main clip to reorder it. **Split** cuts at the playhead. **Edit** includes trim, duplicate and delete.
3. Tap the main track and choose **Adjust** for rotation, center crop, fit, fades, source replacement and either video speed (0.1× to 50×) and mute, or photo duration. Enable **Change pitch with speed** to raise the original audio pitch on faster clips and lower it on slower clips. It defaults to off. Tap **Apply clip changes** to save slider values. Fade in and fade out each run up to ten seconds or the clip duration, whichever is shorter. While paused, drag the main image in the preview to move it. **Center main image** resets its position. **Main track filter** affects original audio across the project. Photos default to three seconds. Use **Replace missing clip** under **Edit** if a main source moved.
4. Add up to 15 text clips, three image overlays, one sticker and one experimental muted video overlay. Type below the preview and tap **Done** to apply. Drag, pinch or twist a visible layer to position, resize or rotate it. Hold a layer edge on the timeline to trim, or hold the middle to move it. Layer times stay fixed when the main track changes. The video overlay loops from project time zero.
5. **Audio** mixes original sound with a looping music bed and up to four additional audio clips. **Track at playhead** imports a file. **Extract audio from video** uses that video's audio without creating a separate file. Scrub inside an audio clip and tap its lane for trims, splits, fades, volume or repositioning. Splits use another slot. Lower the levels if combined audio distorts.
6. Hold the bookmark to mark a beat. Tap to manage markers. They stay out of the exported video. The question mark opens a guide with settings for snapping, haptics, waveforms and automatic resume.
7. **Undo** and **Redo** cover up to 50 changes per session across clips, layers, markers, music and project settings. Reopening a project starts a new history.
8. Tap the resolution to set output size, maximum frame rate and bitrate. The size estimate is approximate. Frame limits drop excess frames without interpolation. **Export** requests H.264 and AAC in Movies/Dahlia and tone maps HDR to SDR. **Cover** saves a separate JPEG in Pictures/Dahlia. Leave the app open with space for both a temporary file and its saved copy.

## Local drafts

Drafts save automatically in app-private preferences. Use the menu next to a project to rename, duplicate, recover a previous edit when available, or delete it. Drafts reference your originals. Keep those files available and grant continued access through Android's file picker. Deleting the app or clearing its data removes drafts. Export important work first. The app uses internet access for feedback. Editing stays local and requires no recording or broad media permissions.

## Development

Open this directory in Android Studio with JDK 17 and Android SDK 35. Use the included Gradle wrapper.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use gradlew.bat. The usual debug APK location is app/build/outputs/apk/debug/app-debug.apk. The release signing key is intentionally excluded. An independent build uses another key and cannot update that installation in place. Keep signing keys and credentials outside the repository.

Robolectric runs on Android 13, 14 and 15 (API 33–35). Android 10 remains the minimum install version. The project tests exercise timeline boundaries, randomized splitting, undo and redo, audio processing, placement, Android layouts, draft recovery and Media3 composition setup. Robolectric tests use synthetic references and do not render real footage.

## Device testing

Test real clips and exports on the S23 FE, especially mixed portrait and landscape footage, silent clips, 1080p60 playback, overlay timing after cuts, long audio sync and export cancellation. Video overlay requires multiple hardware decoders and remains experimental. Codec capabilities vary. Test thermal behavior, memory, Android gesture and button navigation, and storage exhaustion. Review project recovery, accessibility, release signing, dependency notices and public branding before publishing.

## License

Dahlia Android is free software under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). You may use, study, modify and redistribute it under those terms. Dahlia comes without warranty, including any implied warranty of merchantability or fitness for a particular purpose.

If you distribute an APK, provide its complete corresponding source as required by GPLv3. For downloads, offer the matching source alongside the APK at no additional charge. Keep the license and copyright notices, and mark modified versions with the changes and dates. Editing a video with Dahlia does not by itself put that video under the GPL.

See [third-party notices](THIRD_PARTY_NOTICES.md), [how to contribute](CONTRIBUTING.md) and [branding guidance](BRANDING.md).
