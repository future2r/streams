# Streams

Shows how Java streams work, step by step, with Java 27 and JavaFX 27. When a design question is open, ask instead of
guessing.

## Build

- Maven Wrapper on JDK 27 (`JAVA_HOME`); compiling, tests, `exec:exec`, jlink and jpackage use the JDK 27 toolchain from
  `~/.m2/toolchains.xml`.
- `mvnw verify`: compiles with `-Xlint:all -Werror`, runs Checkstyle (also on tests), all tests, and javadoc with
  doclint (every public and protected element needs a complete doc comment).
- `mvnw compile exec:exec` starts the application; `mvnw -Ppackage package` builds `target/image`, `target/dist` and a
  ZIP.
- Project-specific values go into the POM's "Project" properties; all versions are pinned as properties (updates:
  `mvnw versions:display-plugin-updates versions:display-property-updates`).

## Rules

- Never start the application without asking first: it opens a window on the user's PC.
- Run `mvnw verify` before every commit and commit only if it passes; then check the diff for leftovers (debug output,
  commented-out code, missing tests).
- Everything is in English: code, identifiers, Javadoc, documentation.
- Documentation describes the current state briefly: no history, no user manual, nothing the code already says.
- Doc comments are Markdown only (`///`, JEP 467), never `/** */`.
- `var` wherever the type stays exactly the same (not with `null`, lambdas, array initializers, widening or boxing).
- `final` on every local variable, pattern variable, parameter and catch parameter that is not reassigned; instance fields always
  with `this.` (Checkstyle enforces both).
- `Main` in the root package only launches `StreamsApp`, the JavaFX application class.
- Settings use `java.util.prefs` under `name/ulbricht/streams`; tests use the in-memory preferences factory.
- Text files follow `.editorconfig`.

## Project specifics

- Only `view` and the root package may use JavaFX. `model` depends on no other package. `run` records a pipeline as a
  real stream; `diagram` computes the picture from the recording without drawing it.
- Elements never overlap in the picture, however many there are: `diagram` reserves the space for the whole run.
- MVVM: `MainViewModel` holds all state and commands and needs no running JavaFX; `MainViewController` only binds and
  forwards. The UI is built in FXML where possible, in Java only what is drawn or computed.
- Colors are defined only in `MainView.css` (dark in the media query).
- Every text exists in `messages.properties` (English) and `messages_de.properties` (German); `MessagesTest` checks
  the keys.
- Tests need no display: JavaFX runs headless (`test.jvm.options`).
- UI without a window: `mvnw test -Dtest=MainViewTest` with `-Dscreenshots=target/screenshots` (every example, light in
  English and dark in German) or `-Dscreenshot=docs/screenshot.png` (the picture of the README; render it again after a
  visible change).
- Examples (`examples/` in the resources) are files of the application: every one needs an entry in `Example`, a
  title, a description in English and German (in the file, `xml:lang`), and has to fit into the window.
- Icons (PNG/ICO/ICNS) are never edited by hand: change `tools/IconGenerator.java`, run
  `java tools/IconGenerator.java` and commit its output.
