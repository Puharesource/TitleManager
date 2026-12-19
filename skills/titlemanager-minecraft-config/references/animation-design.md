# Designing readable TitleManager animations

Start with the exact words a player needs to read. Show a still version, then describe one loop in seconds. A useful preview for a quest board might be “Quests stays visible. A white reflection crosses it in 1.5 seconds, then the heading rests for 3 seconds. The rows stay still.”

## Choose the motion

| Player goal | Approach | Check in the preview |
| --- | --- | --- |
| Recognise a persistent heading | Sweep a soft highlight over the existing letters. | The name stays in place. In greyscale you can follow the bright band from one end to the other. |
| Notice a change in status | Pulse a short label or icon from its base colour to a lighter tone and back. | Keep the status in words or numbers. The effect can disappear without losing information. |
| Read an animated gradient | Move the colours through a mirrored sequence. Keep the loop duration similar for short and long names. | Check the turn at each end and the last-to-first step. A short name should still give a player time to read. |
| See a name revealed | Type or unscramble a few characters at a time, then hold the complete name. | Keep combining marks and emoji together. Use similar-width substitute letters. Avoid repeatedly hiding a persistent label. |
| Read changing instructions or stats | Keep the heading steady and rotate complete lines. | Try the longest expanded name and the widest value. Check every line at narrow GUI sizes and leave enough time to read it aloud. |

Keep a countdown number, critical warning or command legible even during motion. If the brief calls for minimal motion, show the full text and update only the changing values.

## Reuse a working sweep

For an RGB-capable setup, copy the [Sidebar](../examples/shine/scoreboard.yml) and [quest-shine frames](../examples/shine/animations/quest-shine.txt) into the same relative paths under `plugins/TitleManager/` in a fresh candidate. For an existing Sidebar, merge the title and animation with the existing format and refresh settings. Keep its rows and world overrides. The example uses legacy formatting with RGB codes. Check the [compatibility table](configuration.md) before choosing it.

- The title references `${quest-shine}`. The file begins and ends with the same gradient held for 30 ticks. Between those holds, 30 one-tick frames move the reflection across the word. At 20 ticks per second the loop takes 4.5 seconds. The two holds meet across the loop boundary.
- The example refreshes every 50 ms. For a display sampled every 100 ms, try 15 moving frames held for two ticks each to keep the same travel time. Check actual playback before increasing refresh frequency. Extra updates cost work and a slower display can skip intermediate colours.
- To change the word, regenerate the frames for its visible characters. A literal search for “Quests” misses the formatting between letters. Keep live player names and unpredictable placeholder lengths on a separate line when a sweep needs fixed positions.
- For legacy colours, adapt the [Ravenhold Player list](../examples/ravenhold/player-list.yml) and [its frames](../examples/ravenhold/animations/ravenhold.txt). A small white centre and yellow edges travel over a steady gold word. Each moving step lasts three ticks. The Player list refreshes every tick. If a display waits as long as a moving step before updating, it can skip the next letter. Replay a full loop and check that the highlight reaches every letter. The simple built-in `${shine:[0;2;0][&6;&e]Ravenhold}` is also available for a two-colour pass.

## Tune the light and timing

Use the exact names and argument forms in the [registered syntax](configuration.md) for the installed release. Prefer a built-in effect when it fits. Use a frame file for custom motion.

1. Choose a resting gradient that reads against the actual sky, terrain or panel. Reserve the brightest colour for the moving highlight. If mint and white look identical in greyscale, deepen the mint and check the resting word again. For a strong shine, try roughly 3:1 contrast between the resting and peak colour of each letter. This is a design target for that effect, separate from text contrast against the background.
2. For a custom file, move the centre from just outside the first letter to just beyond the last. For a soft edge, take the distance from each letter to the centre, divide by the radius and clamp to 0–1. Blend the letter’s own RGB channels towards white by `(1 + cos(π × distance)) / 2` using that normalised distance. Try a radius of 3.5 letters and narrow it for very short labels. Reapply bold after each colour change.
3. For a pulse, use `(1 − cos(2π × phase)) / 2` over one cycle. Sample from zero up to, but excluding, one. That gives the turn a gentle slope without doubling the first frame at the seam. For a flare, start a highlight at the middle of the name and move it towards both ends. Light matching letters on either side at the same time.
4. Write UTF-8 lines as `[fade-in;stay;fade-out]text` in ticks. Use a longer stay for a quiet hold. Add the durations, including holds, when synchronising separate files. Keep each frame valid for its field. A Boss bar colour takes a supported colour name. Its label can use a separate RGB animation.

Parse the complete export with matching tools, including long names and formatting. If a size limit is reached, sample fewer positions across the whole motion and redistribute the ticks to preserve duration. Check the complete loop on the oldest target client. Record any unverified playback or proxy behaviour.
