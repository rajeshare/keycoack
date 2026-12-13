pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build and verify') {
            steps {
                dir('blind75/keycoack') {
                    sh 'mvn -B -ntp clean verify'
                }
            }
        }

        stage('Deliver main branch artifact') {
            when {
                branch 'main'
            }
            steps {
                archiveArtifacts artifacts: 'blind75/keycoack/target/*.jar', fingerprint: true
            }
        }
    }

    post {
        always {
            junit testResults: 'blind75/keycoack/target/surefire-reports/*.xml', allowEmptyResults: true
        }
    }
}
