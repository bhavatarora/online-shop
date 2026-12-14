# HappyBag online shop

The code is this folder, `C:\workdir\online-shop` (the git repository). The design and the tracker are kept outside the code, in `C:\workdir`: `C:\workdir\LLD.md`, `C:\workdir\HLD.md`, `C:\workdir\PROGRESS.md` (with `PROGRESS.html`) and `C:\workdir\tools\progress.mjs`. They are not in git.

- `C:\workdir\LLD.md` is the design. `C:\workdir\PROGRESS.md` is the plan and tracker. Read `PROGRESS.md` first, then the parts of `LLD.md` the session needs (always sections 1 and 2).
- Build **only the session the owner names**, then stop. If none is named, propose the next one and wait. **Never start the next session, or the next stage, before the owner has approved the previous one.** Passing tests are not approval.
- After every change to `PROGRESS.md`, run `node tools/progress.mjs` in `C:\workdir`, which updates `PROGRESS.html` for the owner.
- At the start: note the time, set the session to 🟡, check that the existing tests pass, and give the plan in a few lines.
- **Do not use Docker, Compose, Testcontainers or k3d before session 17.** Run and test everything in the terminal as in LLD section 10. Use Java 25 for Maven by setting `JAVA_HOME` in the terminal only; do not change the computer's settings.
- If a tool is missing, give the owner the install command and wait. Never ask for the postgres password.
- While working: tick a task only when it works and its tests pass. Commit after each task, so work can stop at any time.
- At the end: run all tests, set 🔵 with the actual minutes (building time from the clock, without waiting for the owner; add up several sittings), test result, date and commit, update "Now" and "Next", and give the owner: the exact commands to start the app locally, the addresses to open, the test logins, and the "Owner checks" as numbered steps with the expected result. Start the app yourself first and confirm that these steps work. Then wait.
- If the owner reports a problem, fix it in the same session, run the tests again and wait again.
- Only the owner approves. Set ✅ only after they say so. After the last session of a stage, also give the stage check from `PROGRESS.md`, and set the stage to ✅ only after they approve it.
- If the session must stop early: commit, leave it 🟡, and write in "Now" exactly what is finished and what comes next.
- **Git:** follow "Git setup" and "Commit and push" in LLD section 10. Work on `main`. Push only after the owner approves session 2 or a stage; that approval is permission for that one push. Before it, run all tests and check that no secret is in the files or history. Afterwards confirm that the remote has the commit and enter the date under "Pushed" in `PROGRESS.md` (the tracker is outside git, so it is not committed). If a push fails, say so and do not force it.
- Report failing or skipped tests honestly. Never weaken a test to make it pass.
- If `LLD.md` is unclear or cannot work, ask the owner, record it under "Open points" and correct `LLD.md`.
- Do not add features that are not in `LLD.md`.
