# Contributing and review guide

This file records how changes to the app are proposed, reviewed, and accepted, so that a new team member can follow the same process.

## Workflow

1. Create a branch from `main` named for the change, such as `enhancement-three-databases`.
2. Make the change with its tests. Keep unrelated cleanup in a separate branch.
3. Run the checks locally: `./gradlew lintDebug assembleDebug testDebugUnitTest`.
4. Open a pull request. State the problem, the decision, the alternatives considered, and the evidence.
5. Continuous integration must pass before the change is merged to `main`.
6. Tag a release (`v4.0`) only from a commit on `main` that passed.

## Review checklist

| Area | Questions |
|---|---|
| Structure | Does the code sit in the right layer (Activity, ViewModel, repository, domain)? Does a screen know anything about storage? |
| Correctness | Is every branch tested, including empty, boundary, and failure cases? |
| Efficiency | Is the cost stated and justified? Was a performance claim measured? |
| Security | Is all input validated? Are queries parameterized? Does failure leave the data closed, not open? |
| Data | Can an existing user's data survive the change? Is there a migration test? |
| Privacy | Is any new personal data collected, stored, logged, or sent? Can it be avoided? |
| Readability | Do the comments explain why, not only what? Are names clear without them? |

## Decisions

The reason for a decision belongs where the next developer will look: in the file header for a class, in the pull request for a change, and in the README for the architecture. Report measurements as measured, including results that are smaller than expected.
