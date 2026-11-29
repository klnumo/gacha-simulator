param environmentName string
param location string
param resourceToken string
param tags object
param gachaAppExists bool
param gachaFrontendExists bool
@secure()
param emailConnectionString string = ''
param emailSenderAddress string = ''
@description('Custom domain bound to the frontend (for example example.com)')
param customDomainName string
@description('Name of the existing managed certificate for the apex domain')
param managedCertName string
@description('Name of the existing managed certificate for the www subdomain')
param managedCertWwwName string
@secure()
@description('PostgreSQL password for the gacha_user account')
param dbPassword string

resource logAnalytics 'Microsoft.OperationalInsights/workspaces@2021-12-01-preview' = {
  name: 'log-${resourceToken}'
  location: location
  tags: tags
  properties: {
    sku: {
      name: 'PerGB2018'
    }
    retentionInDays: 30
  }
}

resource containerAppEnv 'Microsoft.App/managedEnvironments@2022-10-01' = {
  name: 'cae-${resourceToken}'
  location: location
  tags: tags
  properties: {
    appLogsConfiguration: {
      destination: 'log-analytics'
      logAnalyticsConfiguration: {
        customerId: logAnalytics.properties.customerId
        sharedKey: logAnalytics.listKeys().primarySharedKey
      }
    }
  }
}

resource managedCert 'Microsoft.App/managedEnvironments/managedCertificates@2022-11-01-preview' existing = {
  parent: containerAppEnv
  name: managedCertName
}

resource managedCertWww 'Microsoft.App/managedEnvironments/managedCertificates@2022-11-01-preview' existing = {
  parent: containerAppEnv
  name: managedCertWwwName
}

resource containerRegistry 'Microsoft.ContainerRegistry/registries@2022-02-01-preview' = {
  name: 'acr${resourceToken}'
  location: location
  tags: tags
  sku: {
    name: 'Basic'
  }
  properties: {
    adminUserEnabled: true
  }
}

resource communication 'Microsoft.Communication/communicationServices@2023-04-01' = {
  name: 'comm-${resourceToken}'
  location: 'global'
  properties: {
    dataLocation: 'United States'
    linkedDomains: [
      emailDomain.id
    ]
  }
}

resource email 'Microsoft.Communication/emailServices@2023-04-01' = {
  name: 'email-${resourceToken}'
  location: 'global'
  properties: {
    dataLocation: 'United States'
  }
}

resource emailDomain 'Microsoft.Communication/emailServices/domains@2023-04-01' = {
  parent: email
  name: 'AzureManagedDomain'
  location: 'global'
  properties: {
    domainManagement: 'AzureManaged'
    userEngagementTracking: 'Disabled'
  }
}

// Storage Account for Persistence
resource storage 'Microsoft.Storage/storageAccounts@2021-09-01' = {
  name: 'st${resourceToken}'
  location: location
  tags: tags
  sku: {
    name: 'Standard_LRS'
  }
  kind: 'StorageV2'
}

resource fileService 'Microsoft.Storage/storageAccounts/fileServices@2021-09-01' = {
  parent: storage
  name: 'default'
}

resource fileShare 'Microsoft.Storage/storageAccounts/fileServices/shares@2021-09-01' = {
  parent: fileService
  name: 'postgres-data'
  properties: {
    shareQuota: 1
  }
}

// Link Storage to Container App Environment
resource containerAppEnvStorage 'Microsoft.App/managedEnvironments/storages@2022-10-01' = {
  parent: containerAppEnv
  name: 'postgres-storage'
  properties: {
    azureFile: {
      accountName: storage.name
      shareName: fileShare.name
      accessMode: 'ReadWrite'
      accountKey: storage.listKeys().keys[0].value
    }
  }
}

// Postgres Container App
resource postgres 'Microsoft.App/containerApps@2022-10-01' = {
  name: 'gacha-postgres'
  location: location
  tags: tags
  properties: {
    managedEnvironmentId: containerAppEnv.id
    configuration: {
      ingress: {
        external: false
        targetPort: 5432
        transport: 'tcp'
      }
      secrets: [
        {
          name: 'db-password'
          value: dbPassword
        }
      ]
    }
    template: {
      containers: [
        {
          name: 'postgres'
          image: 'postgres:16-alpine'
          env: [
            { name: 'POSTGRES_DB', value: 'gacha_db' }
            { name: 'POSTGRES_USER', value: 'gacha_user' }
            { name: 'POSTGRES_PASSWORD', secretRef: 'db-password' }
            { name: 'PGDATA', value: '/var/lib/postgresql/data/pgdata' }
          ]
          resources: {
            cpu: json('0.5')
            memory: '1.0Gi'
          }
          volumeMounts: [
            {
              volumeName: 'postgres-data'
              mountPath: '/var/lib/postgresql/data'
            }
          ]
        }
      ]
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
      volumes: [
        {
          name: 'postgres-data'
          storageName: 'postgres-storage'
          storageType: 'AzureFile'
        }
      ]
    }
  }
  dependsOn: [
    containerAppEnvStorage
  ]
}

// Redis Container App
resource redis 'Microsoft.App/containerApps@2022-10-01' = {
  name: 'gacha-redis'
  location: location
  tags: tags
  properties: {
    managedEnvironmentId: containerAppEnv.id
    configuration: {
      ingress: {
        external: false
        targetPort: 6379
        transport: 'tcp'
      }
    }
    template: {
      containers: [
        {
          name: 'redis'
          image: 'redis:7-alpine'
          resources: {
            cpu: json('0.25')
            memory: '0.5Gi'
          }
        }
      ]
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
    }
  }
}

// Backend App
resource gachaApp 'Microsoft.App/containerApps@2022-10-01' = {
  name: 'gacha-app'
  location: location
  tags: union(tags, { 'azd-service-name': 'gacha-app' })
  properties: {
    managedEnvironmentId: containerAppEnv.id
    configuration: {
      ingress: {
        external: false
        targetPort: 8080
        transport: 'http'
      }
      registries: [
        {
          server: containerRegistry.properties.loginServer
          username: containerRegistry.listCredentials().username
          passwordSecretRef: 'acr-password'
        }
      ]
      secrets: [
        {
          name: 'acr-password'
          value: containerRegistry.listCredentials().passwords[0].value
        }
        {
          name: 'email-connection-string'
          value: empty(emailConnectionString) ? communication.listKeys().primaryConnectionString : emailConnectionString
        }
        {
          name: 'db-password'
          value: dbPassword
        }
      ]
    }
    template: {
      containers: [
        {
          name: 'gacha-app'
          image: gachaAppExists ? '${containerRegistry.properties.loginServer}/gacha-app:latest' : 'mcr.microsoft.com/azuredocs/containerapps-helloworld:latest'
          env: [
            { name: 'DATABASE_URL', value: 'jdbc:postgresql://gacha-postgres:5432/gacha_db' }
            { name: 'DATABASE_USER', value: 'gacha_user' }
            { name: 'DATABASE_PASSWORD', secretRef: 'db-password' }
            { name: 'REDIS_HOST', value: 'gacha-redis' }
            { name: 'REDIS_PORT', value: '6379' }
            { name: 'AZURE_COMMUNICATION_CONNECTION_STRING', secretRef: 'email-connection-string' }
            { name: 'EMAIL_SENDER_ADDRESS', value: emailSenderAddress }
          ]
          resources: {
            cpu: json('0.5')
            memory: '1.0Gi'
          }
        }
      ]
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
    }
  }
}

// Frontend App
resource gachaFrontend 'Microsoft.App/containerApps@2022-10-01' = {
  name: 'gacha-frontend'
  location: location
  tags: union(tags, { 'azd-service-name': 'gacha-frontend' })
  properties: {
    managedEnvironmentId: containerAppEnv.id
    configuration: {
      ingress: {
        external: true
        targetPort: 80
        transport: 'http'
        customDomains: [
          {
            name: customDomainName
            bindingType: 'SniEnabled'
            certificateId: managedCert.id
          }
          {
            name: 'www.${customDomainName}'
            bindingType: 'SniEnabled'
            certificateId: managedCertWww.id
          }
        ]
      }
      registries: [
        {
          server: containerRegistry.properties.loginServer
          username: containerRegistry.listCredentials().username
          passwordSecretRef: 'acr-password'
        }
      ]
      secrets: [
        {
          name: 'acr-password'
          value: containerRegistry.listCredentials().passwords[0].value
        }
      ]
    }
    template: {
      containers: [
        {
          name: 'gacha-frontend'
          image: gachaFrontendExists ? '${containerRegistry.properties.loginServer}/gacha-frontend:latest' : 'mcr.microsoft.com/azuredocs/containerapps-helloworld:latest'
          resources: {
            cpu: json('0.25')
            memory: '0.5Gi'
          }
        }
      ]
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
    }
  }
}

output AZURE_CONTAINER_REGISTRY_ENDPOINT string = containerRegistry.properties.loginServer
output AZURE_CONTAINER_REGISTRY_NAME string = containerRegistry.name
output AZURE_COMMUNICATION_SERVICE_NAME string = communication.name
output AZURE_EMAIL_SERVICE_NAME string = email.name
output AZURE_EMAIL_DOMAIN_NAME string = emailDomain.name
