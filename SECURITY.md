# Security policy

- Use TIDEUS only on your own PC and phone.
- Keep the API reachable only over your private Tailscale network.
- Do not router-port-forward the management port or expose it publicly.
- Keep Windows Firewall enabled and run the included rule script to allow only Tailscale IPv4 sources.
- Treat pairing codes and bearer tokens as credentials.
- Pairing codes expire and can be used once. The PC stores token hashes; Android stores its token encrypted with Android Keystore.
- To revoke all paired devices, stop TIDEUS and delete `%LOCALAPPDATA%\\TideusVirtualEngine\\tokens.json`.
- The remote API exposes a small allow-list of operations; it does not expose arbitrary shell execution.
