# MultiTiers progressive Ashfall loading

Changes in this build:
- Player search now requests each configured Ashfall tierlist endpoint independently:
  cistiers, atiers, mytiers, pvphq, pvptiers, mcpvp, subtiers, novatiers, mctiers.
- Up to six requests run concurrently on the dedicated search executor.
- Each successful tierlist is merged into the current profile and published to the Minecraft client immediately.
- Every partial profile is saved through the existing disk cache, so a later search can reuse the latest successful data.
- The full player endpoint is requested in parallel as a metadata/fallback source. It does not block individual tierlist results.
- A failed or missing tierlist does not erase successful results from other endpoints.
- The `/mtiers <nickname>` command uses the same progressive loading flow.

Notes:
- The CISTiers endpoint shape was confirmed against the supplied Ashfall example. Other endpoint slugs follow the existing tierlist identifiers in the project; their availability depends on Ashfall.
- If an individual endpoint returns 404 or an unsupported response, the full-profile request can still populate that tierlist.
- Build verification could not complete in this environment because Gradle 9.8.2 could not be downloaded (DNS/network unavailable). Please run `gradlew.bat build` locally before installing.
