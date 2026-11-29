targetScope = 'subscription'

@minLength(1)
@maxLength(64)
@description('Name of the the environment which is used to generate a short unique hash used in all resources.')
param environmentName string

@minLength(1)
@description('Primary location for all resources')
param location string

@secure()
@description('Azure Communication Services Connection String')
param emailConnectionString string = ''

@description('Email Sender Address')
param emailSenderAddress string = ''

@secure()
@description('PostgreSQL password')
param dbPassword string

param customDomainName string
param managedCertName string
param managedCertWwwName string

param gachaAppExists bool = false
param gachaFrontendExists bool = false

// Generate a unique token to be used in naming resources.
var resourceToken = toLower(uniqueString(subscription().id, environmentName, location))
var tags = { 'azd-env-name': environmentName }

resource rg 'Microsoft.Resources/resourceGroups@2021-04-01' = {
  name: 'rg-${environmentName}'
  location: location
  tags: tags
}

module resources './resources.bicep' = {
  name: 'resources'
  scope: rg
  params: {
    environmentName: environmentName
    location: location
    resourceToken: resourceToken
    tags: tags
    gachaAppExists: gachaAppExists
    gachaFrontendExists: gachaFrontendExists
    emailConnectionString: emailConnectionString
    emailSenderAddress: emailSenderAddress
    dbPassword: dbPassword
    customDomainName: customDomainName
    managedCertName: managedCertName
    managedCertWwwName: managedCertWwwName
  }
}

output AZURE_CONTAINER_REGISTRY_ENDPOINT string = resources.outputs.AZURE_CONTAINER_REGISTRY_ENDPOINT
output AZURE_CONTAINER_REGISTRY_NAME string = resources.outputs.AZURE_CONTAINER_REGISTRY_NAME
output AZURE_RESOURCE_GROUP string = rg.name
output AZURE_COMMUNICATION_SERVICE_NAME string = resources.outputs.AZURE_COMMUNICATION_SERVICE_NAME
output AZURE_EMAIL_SERVICE_NAME string = resources.outputs.AZURE_EMAIL_SERVICE_NAME
output AZURE_EMAIL_DOMAIN_NAME string = resources.outputs.AZURE_EMAIL_DOMAIN_NAME
