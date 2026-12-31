# Reporting security and privacy concerns

Use [Report a vulnerability](https://github.com/ujjwali2s/SignalPilot/security/advisories/new) for a private report to the repository maintainers. Keep sensitive findings out of public issues, discussions and pull requests. If the form is unavailable, ask the maintainer for a private contact channel without describing the vulnerability.

Include the affected version or commit, edition, Android or desktop version, impact and minimal reproduction using synthetic data. Remove credentials, device and subscriber IDs, network names, IP addresses and locations. Do not attach a real session token, signing key or raw telemetry export.

Priority areas include unwanted network traffic, permission handling, unsafe imports, data leaks in exports and unauthorized access to the loopback API. Test only on devices and data you control. If a session token was exposed, stop the API and remove the USB forward before starting a new session.

The project is pre-release. Current main and the latest release candidate are the maintenance targets. Maintainers will triage reports privately, coordinate a fix and agree on disclosure timing with the reporter where possible. There is no guaranteed response time or bounty.
