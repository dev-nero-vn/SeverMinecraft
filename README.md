# Tideus Remote

Android remote-screen prototype. See [TideusRemote/README_VI.md](TideusRemote/README_VI.md) for setup and limitations.

The Host app requests Android screen-capture consent and optional Accessibility permission. The Viewer displays the live WebRTC stream and forwards taps/swipes/navigation actions. Both devices must have a configured signaling server; STUN-only traversal does not guarantee every network pair will connect.
