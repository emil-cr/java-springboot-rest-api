param(
    [Parameter(Mandatory = $true)]
    [string]$SONAR_TOKEN
)


Write-Host "Token: $SONAR_TOKEN"
$env:SONAR_TOKEN = $SONAR_TOKEN
mvn -B -ntp clean verify sonar:sonar

Write-Host "SonarQube analysis completed successfully."