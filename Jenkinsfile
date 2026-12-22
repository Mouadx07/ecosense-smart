// Continuous deployment on the local Docker Desktop host.
// Only the services touched since the last successful build are tested, analysed, rebuilt and redeployed.

import groovy.transform.Field

@Field def UNITS = [
    'config-server'            : [dir: 'infra/config-server',               kind: 'java',   deploy: true],
    'observation-service'      : [dir: 'services/observation-service',      kind: 'java',   deploy: true],
    'prediction-service'       : [dir: 'services/prediction-service',       kind: 'java',   deploy: true],
    'environment-alert-service': [dir: 'services/environment-alert-service', kind: 'java',   deploy: true],
    'api-gateway'              : [dir: 'infra/api-gateway',                 kind: 'java',   deploy: true],
    'ai-inference'             : [dir: 'services/ai-inference',             kind: 'python', deploy: true],
    'frontend'                 : [dir: 'frontend',                          kind: 'node',   deploy: true],
    'simulator'                : [dir: 'tools/simulator',                   kind: 'script', deploy: false],
]

// Files every service depends on: any change here rebuilds and redeploys everything.
@Field def SHARED = ['docker-compose.yml', 'Jenkinsfile', 'api/', 'events/', 'infra/config-repo/',
                    'infra/keycloak/', 'infra/keycloak-theme/', 'infra/prometheus/', 'infra/grafana/']

// Redeployment order, each group healthy before the next one starts.
@Field def DEPLOY_ORDER = [
    ['config-server'],
    ['ai-inference'],
    ['observation-service', 'prediction-service', 'environment-alert-service'],
    ['api-gateway'],
    ['frontend'],
]

@Field def selected = []
@Field def deployed = []
@Field def selectionReason = ''

pipeline {
    agent any

    options {
        timeout(time: 45, unit: 'MINUTES')
        timestamps()
        buildDiscarder(logRotator(numToKeepStr: '15'))
        disableConcurrentBuilds()
        skipDefaultCheckout()
    }

    parameters {
        booleanParam(name: 'FULL_BUILD', defaultValue: false, description: 'Test, rebuild and redeploy every service')
        booleanParam(name: 'SCAN', defaultValue: false, description: 'Scan the new images with Trivy (report only)')
        booleanParam(name: 'PUBLISH', defaultValue: false, description: 'Push the new images to ghcr.io (main only)')
    }

    environment {
        GITHUB_REPO = 'Mouadx07/ecosense-smart'
        COMPOSE_PROJECT_NAME = 'ecosense'
    }

    stages {
        stage('Checkout') {
            steps {
                script {
                    def scmVars = checkout scm
                    env.GIT_COMMIT = scmVars.GIT_COMMIT
                    env.SHORT_SHA = scmVars.GIT_COMMIT.take(7)
                    // SonarQube dates each line with git blame to tell new code from old
                    sh 'test "$(git rev-parse --is-shallow-repository)" = false'
                    // compose needs the stack variables even to build; the deployment clone holds the real ones
                    env.STACK_ENV_FILE = fileExists("${env.DEPLOY_DIR}/.env") ? "${env.DEPLOY_DIR}/.env" : "${env.WORKSPACE}/.env.example"
                    selected = selectUnits(scmVars.GIT_PREVIOUS_SUCCESSFUL_COMMIT)
                    currentBuild.description = selected ? "${selectionReason}: ${selected.join(', ')}" : 'no service changed'
                    echo currentBuild.description
                    notifyGitHub('pending', "Building ${selected ? selected.join(', ') : 'nothing'}")
                    sh 'rm -rf reports && mkdir -p reports'
                }
            }
        }

        stage('Services') {
            when { expression { selected } }
            steps {
                script {
                    def branches = [failFast: false]
                    for (unit in selected) {
                        def name = unit
                        branches[name] = {
                            stage("${name} · Test") { testUnit(name) }
                            if (analysed()) {
                                stage("${name} · Quality Gate") { qualityGate(name) }
                            }
                            if (UNITS[name].deploy) {
                                stage("${name} · Image") { buildImage(name) }
                                if (params.SCAN) {
                                    stage("${name} · Scan") { scanImage(name) }
                                }
                            }
                        }
                    }
                    parallel branches
                }
            }
        }

        stage('Deploy') {
            when {
                allOf {
                    branch 'main'
                    expression { selected.any { UNITS[it].deploy } }
                }
            }
            steps {
                script { deploy() }
            }
        }

        stage('Smoke test') {
            when {
                allOf {
                    branch 'main'
                    expression { deployed }
                }
            }
            steps {
                script { smokeTest() }
            }
        }

        stage('Publish') {
            when {
                allOf {
                    branch 'main'
                    expression { params.PUBLISH && deployed }
                }
            }
            steps {
                script { publishImages() }
            }
        }
    }

    post {
        always {
            archiveArtifacts artifacts: 'reports/**', allowEmptyArchive: true
        }
        success {
            notifyGitHub('success', summary())
        }
        unstable {
            notifyGitHub('success', "${summary()} (unstable)")
        }
        failure {
            notifyGitHub('failure', "Failed · ${summary()}")
        }
        aborted {
            notifyGitHub('error', 'Build aborted')
        }
    }
}

def selectUnits(String previous) {
    def all = UNITS.keySet() as List
    if (params.FULL_BUILD) {
        selectionReason = 'full build requested'
        return all
    }
    if (!previous || sh(returnStatus: true, script: "git cat-file -e ${previous}^{commit}") != 0) {
        selectionReason = 'no previous successful build'
        return all
    }
    def files = sh(returnStdout: true, script: "git diff --name-only ${previous} HEAD").tokenize('\n')
        .findAll { !it.endsWith('.md') && !it.startsWith('docs/') }
    def shared = files.findAll { f -> SHARED.any { f == it || f.startsWith(it) } }
    if (shared) {
        selectionReason = "shared files changed (${shared.take(3).join(', ')})"
        return all
    }
    def units = all.findAll { name -> files.any { it.startsWith(UNITS[name].dir + '/') } }
    if (files.any { it.startsWith('models/') } && !units.contains('ai-inference')) {
        units << 'ai-inference'
    }
    selectionReason = "changed since ${previous.take(7)}"
    return units
}

def testUnit(String name) {
    def unit = UNITS[name]
    switch (unit.kind) {
        case 'java':
            // Testcontainers starts databases and Kafka next to the running stack: two modules at a time
            lock(label: 'testcontainers', quantity: 1) {
                try {
                    dir(unit.dir) {
                        if (analysed()) {
                            withSonar { sh './mvnw -B -ntp verify sonar:sonar' }
                        } else {
                            sh './mvnw -B -ntp verify'
                        }
                    }
                } finally {
                    junit allowEmptyResults: true, testResults: "${unit.dir}/target/surefire-reports/*.xml"
                }
            }
            break
        case 'python':
            // no bind mount from the workspace: the daemon cannot see it, so the models are copied in
            try {
                sh """
                    docker build -q -t ecosense/ai-inference:test-${env.SHORT_SHA} ${unit.dir}
                    cid=\$(docker create ecosense/ai-inference:test-${env.SHORT_SHA} pytest -q --junitxml=/tmp/pytest.xml --cov --cov-report=xml:/tmp/coverage.xml)
                    echo "\$cid" > reports/ai-inference.cid
                    docker cp models/. "\$cid":/models
                    docker start -a "\$cid"
                    docker cp "\$cid":/tmp/coverage.xml ${unit.dir}/coverage.xml
                """
            } finally {
                sh '''
                    cid=$(cat reports/ai-inference.cid 2>/dev/null) || exit 0
                    docker cp "$cid":/tmp/pytest.xml reports/ai-inference-pytest.xml || true
                    docker rm -f "$cid" > /dev/null
                    rm -f reports/ai-inference.cid
                '''
                junit allowEmptyResults: true, testResults: 'reports/ai-inference-pytest.xml'
            }
            scanSources(unit.dir)
            break
        case 'node':
            try {
                dir(unit.dir) {
                    sh '''
                        npm ci --no-audit --no-fund
                        npm test -- --coverage --reporter=default --reporter=junit --outputFile.junit=../reports/frontend-vitest.xml
                        npm run build
                    '''
                }
            } finally {
                junit allowEmptyResults: true, testResults: 'reports/frontend-vitest.xml'
            }
            scanSources(unit.dir)
            break
        default:
            dir(unit.dir) {
                sh '''
                    python3 -m coverage run -m unittest -v
                    python3 -m coverage xml
                '''
            }
            scanSources(unit.dir)
    }
}

// SonarQube Community Build keeps a single branch per project
def analysed() {
    return env.BRANCH_NAME == 'main'
}

def withSonar(Closure body) {
    withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
        withEnv(['SONAR_HOST_URL=http://sonarqube:9000']) { body() }
    }
}

def scanSources(String path) {
    if (!analysed()) {
        return
    }
    // the daemon cannot see the workspace: the scanner takes over the volumes of this container instead
    withSonar {
        sh """
            rm -rf ${path}/.scannerwork
            docker run --rm --network ecosense-net --volumes-from "\$(hostname)" --user "\$(id -u):\$(id -g)" \\
                -v sonar-scanner-cache:/opt/sonar-scanner/.sonar/cache -e SONAR_HOST_URL -e SONAR_TOKEN \\
                -w "\$WORKSPACE/${path}" sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0 \\
                -Dsonar.working.directory=.scannerwork
        """
    }
}

def qualityGate(String name) {
    // waitForQualityGate checks the last analysis recorded in the build, whichever branch it came from:
    // record this unit's report and wait for its result while holding the lock
    def report = UNITS[name].kind == 'java' ? 'target/sonar/report-task.txt' : '.scannerwork/report-task.txt'
    lock('sonar-quality-gate') {
        dir(UNITS[name].dir) {
            // without a report the plugin would silently fall back to another unit's analysis
            sh "grep -q 'projectKey=ecosense-${name}\$' ${report}"
            withSonarQubeEnv('sonarqube') { echo "Quality gate of ecosense-${name}" }
        }
        timeout(time: 5, unit: 'MINUTES') {
            waitForQualityGate abortPipeline: true
        }
    }
}

def buildImage(String name) {
    // the commit tag is the image reference compose deploys, so a new tag recreates the container
    sh """
        IMAGE_TAG=${env.SHORT_SHA} docker compose --env-file "${env.STACK_ENV_FILE}" build ${name}
        docker tag ecosense/${name}:${env.SHORT_SHA} ecosense/${name}:latest
    """
}

def scanImage(String name) {
    catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
        sh """
            docker run --rm -v /var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache \
                aquasec/trivy image --quiet --no-progress --severity HIGH,CRITICAL --exit-code 1 \
                ecosense/${name}:${env.SHORT_SHA} > reports/trivy-${name}.txt
        """
    }
}

def deploy() {
    // compose resolves bind mounts (.git, models, realm, dashboards) from the folder it runs in, and the
    // daemon must see that path too: deploy from the clone on the host, never from this workspace
    sh '''
        test -f "$DEPLOY_DIR/.env" || { echo "Missing $DEPLOY_DIR/.env: copy the stack .env there"; exit 1; }
        cd "$DEPLOY_DIR"
        [ -d .git ] || git init -q
        git config core.fileMode false
        git fetch -q --no-tags "$WORKSPACE" HEAD
        git checkout -q -f -B main FETCH_HEAD
        test "$(git rev-parse HEAD)" = "$GIT_COMMIT"
    '''
    def services = selected.findAll { UNITS[it].deploy }
    if (services.size() == UNITS.count { k, v -> v.deploy }) {
        sh 'cd "$DEPLOY_DIR" && IMAGE_TAG="$SHORT_SHA" docker compose --profile all up -d'
        deployed = services
        return
    }
    for (group in DEPLOY_ORDER) {
        def batch = group.findAll { services.contains(it) }
        if (batch) {
            sh "cd \"\$DEPLOY_DIR\" && IMAGE_TAG=\"\$SHORT_SHA\" docker compose up -d --no-deps ${batch.join(' ')}"
            waitHealthy(batch, 180)
            deployed.addAll(batch)
        }
    }
}

def waitHealthy(List services, int seconds) {
    withEnv(["SERVICES=${services.join(' ')}", "TIMEOUT=${seconds}"]) {
        sh '''
            set +x
            cd "$DEPLOY_DIR"
            deadline=$(( $(date +%s) + TIMEOUT ))
            for svc in $SERVICES; do
                cid=$(docker compose ps -q "$svc")
                [ -n "$cid" ] || { echo "$svc: no container"; exit 1; }
                while :; do
                    state=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$cid")
                    if [ "$state" = healthy ] || [ "$state" = running ]; then break; fi
                    if [ "$(date +%s)" -ge "$deadline" ]; then
                        echo "$svc is $state after ${TIMEOUT}s"
                        docker compose logs --tail=40 "$svc"
                        exit 1
                    fi
                    sleep 5
                done
                echo "$svc: $state ($(echo "$cid" | cut -c1-12))"
            done
        '''
    }
}

def smokeTest() {
    def services = (deployed + ['consul', 'ai-inference', 'api-gateway']).unique()
    waitHealthy(services, 180)
    // inside Jenkins localhost is this container: published ports through the host, internal ones by name
    sh '''
        cd "$DEPLOY_DIR"
        port() { sed -n "s/^$1=//p" .env | tr -d '\\r'; }
        curl -fsS --retry 5 --retry-delay 5 --retry-all-errors \
            "http://host.docker.internal:$(port API_GATEWAY_PORT)/actuator/health" | grep -q '"status":"UP"'
        curl -fsS "http://host.docker.internal:$(port CONSUL_PORT)/v1/status/leader" | grep -q ':'
        curl -fsS http://ai-inference:8000/health > /dev/null
        echo "gateway, consul and ai-inference are up"
    '''
    sh 'docker compose --project-directory "$DEPLOY_DIR" --profile all ps --format "table {{.Service}}\\t{{.Status}}\\t{{.ID}}" > reports/compose-ps.txt'
}

def publishImages() {
    withCredentials([usernamePassword(credentialsId: 'github', usernameVariable: 'GH_USER', passwordVariable: 'GH_TOKEN')]) {
        withEnv(["IMAGES=${deployed.join(' ')}"]) {
            sh '''
                owner=$(echo "$GITHUB_REPO" | cut -d/ -f1 | tr '[:upper:]' '[:lower:]')
                echo "$GH_TOKEN" | docker login ghcr.io -u "$GH_USER" --password-stdin
                for name in $IMAGES; do
                    docker tag "ecosense/$name:$SHORT_SHA" "ghcr.io/$owner/ecosense-$name:$SHORT_SHA"
                    docker push -q "ghcr.io/$owner/ecosense-$name:$SHORT_SHA"
                done
                docker logout ghcr.io
            '''
        }
    }
}

def summary() {
    if (!selected) {
        return 'No service changed'
    }
    def built = selected.size() == UNITS.size() ? 'all services' : selected.join(', ')
    def text = "Built: ${built}"
    if (deployed) {
        text += deployed.size() == UNITS.count { k, v -> v.deploy } ? ' · Deployed: all' : " · Deployed: ${deployed.join(', ')}"
    }
    return text
}

def notifyGitHub(String state, String description) {
    // one overall commit status; failing to report must not fail the build
    try {
        withCredentials([usernamePassword(credentialsId: 'github', usernameVariable: 'GH_USER', passwordVariable: 'GH_TOKEN')]) {
            withEnv(["GH_STATE=${state}", "GH_DESC=${description.take(140)}"]) {
                sh '''
                    set +x
                    payload=$(printf '{"state":"%s","context":"jenkins/cd","description":"%s","target_url":"%s"}' \
                        "$GH_STATE" "$GH_DESC" "$BUILD_URL")
                    curl -fsS -o /dev/null -X POST \
                        -H "Authorization: Bearer $GH_TOKEN" -H "Accept: application/vnd.github+json" \
                        -d "$payload" "https://api.github.com/repos/$GITHUB_REPO/statuses/$GIT_COMMIT"
                '''
            }
        }
    } catch (err) {
        echo "GitHub status not sent: ${err}"
    }
}
