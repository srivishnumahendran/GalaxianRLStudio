# Attribution and provenance

## Original game (Team 38)

The game, its Java source (`src/galaxian/**`), artwork (`resources/images/`) and sounds
(`resources/audio/`) come from Team 38's G52GRP second-year group project at the University of
Nottingham, a remake of the Galaxian arcade game for Professor Graham Hutton's project. Team members,
in alphabetical order, as listed in the original README:

- Sri Mahendran
- Mohammed Bait Othman
- Kamil Skora
- Louis Tsang
- Shuchi Zhang
- Xuanhao Zhang

The original README is kept as [`ORIGINAL_README.md`](ORIGINAL_README.md), and the first commit of
this repository holds the original project as it was imported. Galaxian RL Studio adds a headless port
of these rules, a web frontend, RL training and evaluation. It does not claim authorship of the
inherited code, art or sound. The headless simulation in `engine/src/main/java/galaxian/sim/` is
derived from the Team 38 source.

The original project carries **no licence file**. No licence has been added or assumed here.

## Third-party software included in the repository

| Component | Where | Licence and notes |
|---|---|---|
| Slick2D (build #237), by Kevin Glass and contributors | `slick2D/lib/slick.jar`, natives in `slick2D/`. Geometry sources copied unchanged into `engine/src/main/java/org/newdawn/slick/{geom,util/FastTrig}` | Slick2D is distributed by its authors under a BSD-style licence, but the bundled copy has no licence file. See open question 3. The examples jar, javadoc, test data, sources and tools of the bundled distribution are not pushed. |
| LWJGL 2.9.3 | `lwjgl-2.9.3/native`, `lwjgl-2.9.3/doc` (LICENSE, CREDITS), `slick2D/lib/lwjgl*.jar` | BSD-style; see `lwjgl-2.9.3/doc/LICENSE` and the bundled third-party notices under `lwjgl-2.9.3/doc/3rdparty`. |
| JInput, JOrbis, JOgg, IBXM, TinyLine (inside `slick2D/lib`) | `slick2D/lib/*.jar` | Bundled by Slick2D, with their own licences. Needed only by the original desktop game. |

## Dependencies fetched at build time (not in the repository)

| Component | Licence |
|---|---|
| Javalin 7, Eclipse Jetty 12 | Apache-2.0 (Jetty: Apache-2.0 / EPL-2.0) |
| Jackson | Apache-2.0 |
| SLF4J | MIT |
| JUnit 5 | EPL-2.0 (tests only) |
| Python training stack: PyTorch, Stable-Baselines3, Gymnasium, NumPy | BSD-3 / MIT / MIT / BSD-3 (offline training only) |
| Playwright (browser tests only) | Apache-2.0 |
| Docker base images: `eclipse-temurin:21-jre-alpine`, `maven:3.9.9-eclipse-temurin-21`; `caddy:2.10-alpine` (proxy test only) | GPLv2 with Classpath Exception (OpenJDK); Apache-2.0 (Maven, Caddy) |

## Name and trade dress

"Galaxian" is the name of Namco's 1979 arcade game. The Team 38 project is a fan remake made for a
university course, and its artwork imitates the arcade game's look: the title text, sprite designs
and the "WE ARE THE GALAXIANS" banner. Galaxian RL Studio is a non-commercial study project and is not
affiliated with or endorsed by Bandai Namco.

## Open questions before any public release

1. **Team 38 permission.** The repository is private. Before making it public or deploying it, get
   agreement from the other five team members to publish their code, art and sound. Agree on a licence
   too, if one is wanted. None has been chosen.
2. **University.** Check whether the University of Nottingham's coursework rules restrict publishing
   G52GRP work.
3. **Slick2D licence text.** Add the upstream Slick2D licence file to the bundled copy, or remove
   the bundled jars and fetch them at build time. The licence text is not in this repository.
4. **Namco IP.** The game's name and arcade-derived sprites may need renaming or replacement artwork
   for a public deployment, particularly a monetised one. The portfolio title "Galaxian RL Studio"
   uses the trademarked name.
5. **Sound files.** The audio may be sampled from the arcade game. Confirm where the team got them
   before publishing.
