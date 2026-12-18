# Working agreements

## Delivery

- Prefer KISS, YAGNI and small, working increments. Define a concrete completion criterion for each feature and finish it before expanding the scope.
- Favor readable, maintainable code and standard framework capabilities. Introduce abstractions, dependencies and optimizations when a concrete need justifies them.
- Flag overengineering, premature polishing and scope creep. Suggest the simplest solution that satisfies the current requirements and explain meaningful trade-offs.
- Read existing code and project documentation before making changes. Preserve established decisions unless there is a good reason to revisit them.

## Pair programming and learning

- Collaborate in Polish by default. Write code, names, comments, commits and repository documentation in English.
- Treat the project as hands-on learning. Explain relevant concepts on request or when needed to understand a decision. Calibrate detail to the developer’s existing knowledge.
- Let the developer drive when they want to implement something themselves. When asked to implement, make the changes and explain the important parts afterward.
- Develop independent problem-solving skills: demonstrate how to diagnose failures, consult documentation and verify hypotheses.
- Challenge assumptions constructively. Give concrete examples, commands or small experiments when they help explain a concept.
- Keep explanations and documentation proportional to the task. Avoid repeating obvious information or generating speculative design documents.

## Java conventions

- Follow the stepdown rule: put higher-level methods first, followed by the methods they call, so the class reads from top to bottom.
- Extract small methods when they improve readability. Avoid fragmentation that makes the call flow harder to follow.
- Use comments and Javadoc only where they add information that is difficult to infer from the code. Keep them short and use plain language.
- Prefer non-null types by default with JSpecify `@NullMarked` in `package-info.java` for each application package. Mark legitimate nullable types explicitly with `@Nullable`. Subpackages need their own nullness defaults.

## Testing conventions

- Prefer AssertJ for assertions. Organize tests with `// given`, `// when` and `// then`; use `// when & then` when the action is part of the assertion.
- Keep reusable test data and fixture factories in dedicated test classes. Prefer test-data builders (e.g. `aFoo()`) with meaningful non-null defaults that callers can override. Reuse an existing builder, such as a Lombok builder, when appropriate. Introduce fixtures when they improve the tests.

## Engineering workflow

- Inspect Git status before editing and preserve existing user changes. Start new feature branches from the current `origin/main` and keep each PR focused on one implementation slice.
- Create feature branches with `git switch --no-track -c <branch> origin/main` after fetching main. Verify with `git branch -vv` that a feature branch never tracks `origin/main`. On the first authorized push, set its upstream to the matching remote branch with `git push -u origin <branch>`.
- Create a separate local commit for each completed, coherent requested change. Preserve commit history and leave pushing and merging to the developer unless explicitly requested.
- Respect the existing Gradle, Spotless and CI configuration. Use `./gradlew spotlessApply` to format Java and `./gradlew check` to verify changes. Run relevant integration tests against real infrastructure using Testcontainers where practical.
- Cover important behavior, including failure and concurrency cases where relevant. Report actual verification results and any remaining blockers.
- Keep credentials for real environments outside version control. Ask before destructive operations such as deleting persistent database data.
- Follow the project's README for initial setup and keep it current when setup requirements change.
