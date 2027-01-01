# 021: A merge into `dev` builds and pushes the Docker image

**Status:** Approved and coded on 2027-01-01. The ticked criteria were tested on a developer's machine with a local registry. The others need runs on GitHub.
**Module:** none. This only changes the CI file `.github/workflows/cicd.yml`.

| | Today | After |
|---|---|---|
| Merge into `dev` | Nothing is tested or built | Tests, build, push |
| Push to `master` | Tests, build, push | Nothing |
| Pull request to `master` | Tests, build and **push, before the merge** | Nothing |
| Pull request to `dev` | Format check (`format.yml`) | No change |
| Tags | `latest` | `latest` and the commit, for example `sha-fe8c63e` |
| Platforms | `linux/amd64` | `linux/amd64` and `linux/arm64` |

## Context

- **The CI file only knows `master`.** All work is merged into `dev`, and `master` was last updated in September 2025. So the image is not updated.
- **No CI runs the tests for `dev`.** Pull requests only get a format check.
- **The image repository exists in the CI file:** `<DOCKER_USERNAME>/elearning-be`. `compose.yml` names it `thuanvn2002/elearning-be`.
- **The repository secrets exist:** `DOCKER_USERNAME` and `DOCKER_ACCESS_TOKEN`, both from August 2024. The token was replaced on 2027-01-01.

## Decided

- All tests must pass before an image is pushed.
- Each image gets two tags: `latest` and its commit.
- Only `dev` pushes images. The `master` triggers are removed.
- The image works on Intel/AMD and on ARM.
- When three merges come close together, the one in the middle may be skipped.

## Do

- Change `cicd.yml` so that it runs when `dev` gets new commits.
- Keep the image repository and the names of the two secrets.
- Describe the image, its tags and the two secrets briefly in `docs/configuration.md`.

## Don't

- Don't deploy the image to a server.
- Don't build or push on a pull request.
- Don't write the Docker Hub token into a file, a log or the image.
- Don't change `format.yml`, `compose.yml`, `pom.xml` or Java code.
- Don't skip or turn off tests to make the run pass.
- Don't delete old images from Docker Hub.

## Rules

**When it runs**

1. Every merge into `dev` starts one run. A direct push to `dev` does too, because GitHub treats both the same way.
2. Pull requests, other branches and `master` do not start it.

**Test, build, push**

3. The order is: all tests, build the jar, build the image, push. A failed step stops the run, and nothing after it happens.
4. The jar, the image and the commit tag all come from the commit that started the run, even if `dev` has moved on.
5. The image is pushed for `linux/amd64` and `linux/arm64` under the same tags.

**Tags**

6. The commit tag is `sha-` and the first 7 characters of the commit. It always means the same version of the code.
7. `latest` is the newest commit of `dev` whose run succeeded. It never goes back to an older commit, also when somebody runs an old run again.

**Errors**

8. If the tests, the build, the login or the push fail, the run is red and `latest` stays on the image before it.
9. If the push stops halfway, the commit tag may already exist. `latest` must not point to an image where one platform is missing.
10. A failed run can be started again by hand in GitHub, without a new commit.

**Two merges close together**

11. Only one run works at a time. A new merge does not stop the run that is working, it waits.
12. Only the newest merge waits. If a third merge comes while the second still waits, the second is cancelled and gets no image. Its code is part of the third one.

**Security**

13. The Docker Hub login uses only the two repository secrets. The workflow can only read the repository.

## Errors

| What fails | Result of the run | Docker Hub |
|---|---|---|
| A test | Red | No change |
| The jar or the image, on one or both platforms | Red | No change |
| The login: secret missing, token wrong or expired | Red | No change |
| The push | Red | `latest` does not change. The commit tag may exist |

## Notes for planning

- **Rule 1:** the file must be on `dev` to work, so merging this change starts the first run.
- **Rule 3:** today the tests run twice, once alone and once in `mvn package`. Once is enough.
- **Rule 3:** the tests start PostgreSQL and Redis with Testcontainers. `ubuntu-latest` already has Docker.
- **Rule 5:** the `Dockerfile` only copies the jar, so it probably needs no change. First check that `eclipse-temurin:25-jre-alpine` exists for ARM.
- **Rule 7:** running one at a time is not enough, because an old run can be started again. Checking only "is this commit the newest on `dev`" is not enough either: if the next merge then fails its tests, `latest` would miss a good version.
- **Rule 9:** push the commit tag first, and move `latest` only when that is complete.
- **Rule 11:** a run that hangs blocks the next ones, so give the job a time limit.
- **Testing the errors:** use a test branch and a test repository on Docker Hub, so that the real `latest` is not touched.

## Done when

**Normal run**

- [ ] A merge into `dev` starts one run. At the end, Docker Hub has `latest` and `sha-<commit>`, and both are the same image.
- [x] The image lists `linux/amd64` and `linux/arm64`.
- [x] On both platforms, the container starts Java 25 and the app begins to start.
- [ ] The log shows that all tests ran, and ran once.
- [ ] A pull request to `dev` or `master`, a push to another branch and a push to `master` do not start the run.

**Errors**

- [ ] With a failing test, the run is red. No image is built and Docker Hub does not change.
- [ ] With code that does not compile, and with a broken `Dockerfile`, the run is red and Docker Hub does not change.
- [ ] With a wrong token, and with a missing secret, the run is red and Docker Hub does not change.
- [ ] With a token that can only read, the push fails, the run is red and `latest` does not change.
- [ ] After the token is corrected, starting the same run again pushes the image.

**Concurrency**

- [ ] Two merges close together: the second run waits. At the end both commit tags exist, and `latest` is the second commit.
- [ ] Two merges close together, and the second one fails its tests: `latest` is the first commit.
- [ ] Three merges close together: the first and the third get an image, and `latest` is the third commit.
- [x] Starting an old successful run again does not move `latest` back.

**Finally**

- [ ] The token is not in the logs, the image or the repository.
- [x] `docs/configuration.md` describes the image, its tags and the two secrets.
- [x] Only `cicd.yml` and `docs/` changed, and the `Dockerfile` only if ARM needs it.

## Impact on existing work

- **`latest` changes its meaning.** It becomes the newest version of `dev`. A server that uses `latest` gets it the next time it pulls.
- **The new version needs more settings than the old image.** With `prod`, the app does not start without the required variables in `docs/configuration.md`, for example `UI_INSTRUCTOR_URL` and `UI_ADMIN_URL`.
- **Pull requests to `master` no longer run the tests.**
- **`master` keeps the old CI file until `dev` is merged into it.** Until then, a push to `master` or a pull request from an old branch can still push `latest`.

## Known risks, not covered

- **The tests run after the merge.** Broken code can still get into `dev`. It only gets no image.
- **The tests have not run on GitHub for `dev` before.** The first run may find tests that only pass on a developer's machine.
- **Old commit tags stay on Docker Hub** until somebody deletes them.
