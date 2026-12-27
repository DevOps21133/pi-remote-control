# Changelog

## 1.2.0 - 2026-12-27

- The chat follows a long answer while it is written. Before, the view stood still at the first lines of an answer
  as soon as it was longer than the screen, and the new text grew below, out of sight.
- Smooth while Pi writes: words are drawn in step with the screen, and only the paragraph that changes is drawn
  again. Before, every single word redrew the whole answer.
- Scroll up to read while Pi goes on writing; scroll back to the end and the chat follows again.
- Typing while Pi writes no longer loses the keyboard focus.
- Opening the app in the middle of an answer shows that answer from its first word.
- A short network break no longer reloads the conversation: the app goes on where it was.
- The extension sends words that follow each other as one piece.

## 1.1.0 - 2026-12-26

- `/remote` opens a free Cloudflare quick tunnel by itself: no server, no account.
- Short polling instead of one long stream, so it works through any tunnel.
- Scanning a new code updates the saved computer instead of adding a second entry.

## 1.0.0 - 2026-12-26

- First version: `/remote` extension, pairing by QR code, Android app with chat, stop, voice in and read aloud.
