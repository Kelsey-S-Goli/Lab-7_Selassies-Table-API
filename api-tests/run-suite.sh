#!/usr/bin/env bash
# Runs the suite, always writes the report, and exits with the suite's own result.
mvn -o -B test
result=$?

mvn -o -q -B allure:report || result=1

mkdir -p /reports
rm -rf /reports/*
cp -r target/allure-report target/allure-results target/surefire-reports /reports/ || result=1
chmod -R a+rwX /reports
exit $result
