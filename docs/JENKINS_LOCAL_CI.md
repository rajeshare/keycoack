# Local Jenkins CI for pull requests

This setup runs Jenkins locally in Docker and builds this repository's Keycloak Spring Boot service whenever Jenkins discovers a pull request. It uses the repository's GitHub remote, `https://github.com/rajeshare/blind75`, and the Jenkinsfile at `blind75/keycoack/Jenkinsfile`.

The pull request job performs `mvn clean verify` and reports test results. After changes are merged to `main`, Jenkins archives the packaged JAR as a delivery artifact. No deployment target is configured in this repository, so the pipeline does not deploy the application to a server.

## 1. Start the local Jenkins server

Requirements: Docker Desktop running, Java 21 support for the Jenkins controller image (included in the image), and internet access for the initial image/plugin/dependency downloads.

From the project module directory, run:

```sh
cd /Users/maheshare/IdeaProjects/blind75/blind75/keycoack
docker compose -f ci/jenkins/docker-compose.yml up -d --build
```

Jenkins is bound to `127.0.0.1:8090` so it does not conflict with Keycloak on port 8080. The Jenkins home volume keeps jobs and configuration across restarts.

Wait for the first startup to finish:

```sh
docker compose -f ci/jenkins/docker-compose.yml logs -f jenkins
```

Open <http://localhost:8090>. Follow the Jenkins setup wizard. Get the one-time initial password with:

```sh
docker compose -f ci/jenkins/docker-compose.yml exec jenkins \
  cat /var/jenkins_home/secrets/initialAdminPassword
```

Choose **Install suggested plugins** if asked. The image also installs GitHub Branch Source and Pipeline plugins. Create an admin account and finish setup.

## 2. Create credentials for GitHub scanning

The repository is public, so Jenkins can clone source anonymously. GitHub API credentials are still useful for reliable pull request discovery and reporting build status.

Create a GitHub fine-grained personal access token for this repository with the minimum permissions needed to read repository contents and pull requests and write commit statuses/checks if you want status reporting. Keep the token secret. In Jenkins:

1. Open **Manage Jenkins → Credentials → System → Global credentials → Add Credentials**.
2. Choose **Username with password** (username: your GitHub username, password: token), or use the credential type requested by the GitHub Branch Source form.
3. Set an ID such as `github-blind75-read` and save.

For organization-owned repos, grant only the organization and repository access needed. Do not put a GitHub token in the Jenkinsfile or project files.

## 3. Create a Multibranch Pipeline job

1. On the Jenkins dashboard, select **New Item**.
2. Enter `blind75-keycloak-service`, choose **Multibranch Pipeline**, and click **OK**.
3. Under **Branch Sources**, select **Add source → GitHub**.
4. Set **Repository HTTPS URL** to `https://github.com/rajeshare/blind75` and select the GitHub credential created above if using one.
5. In **Behaviors**, enable discovery of branches and pull requests. For pull requests, select **Discover pull requests from origin** and choose the strategy **The current pull request revision** (build the PR head). Do not enable builds from untrusted forks unless you understand that Jenkins executes the pull request's Jenkinsfile and source code.
6. Under **Build Configuration**, choose **by Jenkinsfile** and set **Script Path** to `blind75/keycoack/Jenkinsfile`.
7. To receive updates without exposing Jenkins publicly, configure **Scan Multibranch Pipeline Triggers → Periodically if not otherwise run** with an interval such as **1 minute**. Jenkins checks for newly opened or updated PRs on that schedule.
8. Click **Save**, then **Scan Multibranch Pipeline Now** for the initial discovery.

The repository scan should create jobs for the discovered branches and PRs. Open a PR job to view the build stages and logs.

### Optional: GitHub webhook for faster builds

GitHub cannot send a webhook to `localhost`. For near-immediate builds, Jenkins needs a publicly reachable HTTPS callback URL. You can use a trusted tunnel service and forward it to local port 8090. The GitHub webhook endpoint is:

```text
https://<your-tunnel-host>/github-webhook/
```

In GitHub, open the repository **Settings → Webhooks → Add webhook**. Use that payload URL, choose **application/json**, and select **Pull requests** and **Pushes** events. This setup does not include a webhook-secret validation proxy. Do not expose it through a public tunnel unless you add and configure a trusted reverse proxy or webhook-secret validation layer first. A tunnel also makes the Jenkins login page reachable from the internet. For the current setup, use the one-minute periodic scan above; it needs no public inbound access.

## 4. Pipeline behavior

The Jenkinsfile is located at `Jenkinsfile` in this module. Since the Git repository root is one directory above the module, the multibranch job's Script Path must be `blind75/keycoack/Jenkinsfile`.

For every branch or PR build, the pipeline:

1. Checks out the revision Jenkins discovered.
2. Runs `mvn -B -ntp clean verify` from `blind75/keycoack`.
3. Publishes Maven Surefire test reports when present.
4. On the `main` branch after merge, archives the generated JAR in Jenkins.

The repository currently has no automated test classes, so `verify` compiles and packages the service; add tests under `src/test/java` to make the test stage exercise behavior. The archived JAR is available from the successful `main` build's **Artifacts** section.

## 5. Verify a pull request build

1. Commit and push the Jenkinsfile and CI setup files to a branch.
2. Open a pull request into `main`.
3. Wait for the webhook or scheduled scan.
4. Confirm Jenkins creates the PR job and shows **Build and verify** as successful.
5. After merge, confirm the `main` build archives the JAR.

## 6. Stop Jenkins

Stop the server while keeping Jenkins jobs and configuration:

```sh
docker compose -f ci/jenkins/docker-compose.yml down
```

To start it again, repeat the `up -d` command. Removing the Jenkins volume would permanently erase local Jenkins configuration and job history; do not add `-v` unless you intend to reset Jenkins.

## Troubleshooting

- **Port 8090 is busy:** change the host side of `127.0.0.1:8090:8080` to another free port, then use that port in the browser and webhook tunnel.
- **No PR job appears:** run **Scan Multibranch Pipeline Now** and confirm PR discovery is enabled and the Script Path is `blind75/keycoack/Jenkinsfile`.
- **GitHub API rate limit:** add a repository-scoped read credential to the GitHub Branch Source.
- **No webhook build:** GitHub cannot access a localhost URL. Use the periodic scan or configure an HTTPS tunnel and repository webhook.
- **Maven fails to resolve dependencies:** check that Docker has internet access and inspect the build console for the dependency URL/error.
- **Jenkins finds no Jenkinsfile:** confirm the file is committed on the PR branch and the Script Path matches the path from the repository root.

## Security and deployment scope

This is a local learning setup. Jenkins build code runs inside the Jenkins container. Do not run untrusted pull requests with credentials available, and do not expose this Jenkins instance publicly without a secure HTTPS tunnel or reverse proxy, strong authentication, restricted webhook handling, and appropriate updates. Jenkins recommends using the official `jenkins/jenkins` image; its current LTS image uses Java 21, while the application itself compiles for Java 17.

The current post-merge action delivers a JAR to Jenkins. To add deployment, choose a target (for example a local Docker Compose service, a VM over SSH, or a cloud environment), then define deployment credentials and approval rules for that target.
