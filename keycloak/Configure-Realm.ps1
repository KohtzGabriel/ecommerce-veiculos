[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$BaseUrl,
    [Parameter(Mandatory)][pscustomobject]$Settings
)

$ErrorActionPreference = 'Stop'
$realmName = 'springs'
$customerGroup = 'clientes-springs'
$adminRoot = "$BaseUrl/admin/realms"
$realmRoot = "$adminRoot/$realmName"
$login = @{
    client_id = 'admin-cli'
    grant_type = 'password'
    username = 'springs-local-admin'
    password = $Settings.bootstrapPassword
}
$token = Invoke-RestMethod -Method Post -Uri "$BaseUrl/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' -Body $login
$headers = @{ Authorization = "Bearer $($token.access_token)" }

function New-RegistrationAttribute {
    param(
        [string]$Name,
        [string]$Label,
        [hashtable]$Validators,
        [string]$Type = 'text',
        [string]$Group
    )

    $definition = @{
        name = $Name
        displayName = $Label
        validations = $Validators
        annotations = @{ inputType = $Type }
        permissions = @{
            view = @('admin', 'user')
            edit = @('admin', 'user')
        }
    }
    if ($Group) { $definition.group = $Group }
    $definition
}

$commercialAttributes = @(
    (New-RegistrationAttribute cpf 'CPF' @{
        pattern = @{ pattern = '^(\d{11}|\d{3}\.\d{3}\.\d{3}-\d{2})$'; 'error-message' = 'springsCpfInvalido' }
    })
    (New-RegistrationAttribute dataNascimento 'Data de nascimento' @{ 'iso-date' = @{} } -Type 'html5-date')
    (New-RegistrationAttribute telefone 'Telefone com DDD' @{
        pattern = @{ pattern = '^\(?[1-9]\d\)?\s?\d{4,5}-?\d{4}$'; 'error-message' = 'springsTelefoneInvalido' }
    } -Type 'html5-tel')
    (New-RegistrationAttribute cep 'CEP' @{
        pattern = @{ pattern = '^\d{5}-?\d{3}$'; 'error-message' = 'springsCepInvalido' }
    } -Group 'endereco')
    (New-RegistrationAttribute logradouro 'Logradouro' @{ length = @{ min = 1; max = 120 } } -Group 'endereco')
    (New-RegistrationAttribute numero 'Número' @{ length = @{ min = 1; max = 10 } } -Group 'endereco')
    (New-RegistrationAttribute complemento 'Complemento' @{ length = @{ max = 80 } } -Group 'endereco')
    (New-RegistrationAttribute bairro 'Bairro' @{ length = @{ min = 1; max = 80 } } -Group 'endereco')
    (New-RegistrationAttribute cidade 'Cidade' @{ length = @{ min = 1; max = 80 } } -Group 'endereco')
    (New-RegistrationAttribute estado 'Estado (UF)' @{
        pattern = @{ pattern = '^(?i:AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$'; 'error-message' = 'springsEstadoInvalido' }
    } -Group 'endereco')
)

try {
    $null = Invoke-RestMethod -Uri $realmRoot -Headers $headers
} catch {
    if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }

    $userInfoMappers = foreach ($definition in $commercialAttributes) {
        @{
            name = "cadastro-$($definition.name)"
            protocol = 'openid-connect'
            protocolMapper = 'oidc-usermodel-attribute-mapper'
            consentRequired = $false
            config = @{
                'user.attribute' = $definition.name
                'claim.name' = $definition.name
                'jsonType.label' = 'String'
                'userinfo.token.claim' = 'true'
                'access.token.claim' = 'false'
                'id.token.claim' = 'false'
                'introspection.token.claim' = 'false'
                'lightweight.claim' = 'false'
                'access.tokenResponse.claim' = 'false'
                multivalued = 'false'
            }
        }
    }
    $ports = @(4200, 8080, 8081)
    $clients = @(
        @{
            clientId = 'springs-web'
            name = 'Springs web'
            protocol = 'openid-connect'
            enabled = $true
            publicClient = $false
            clientAuthenticatorType = 'client-secret'
            secret = $Settings.webSecret
            standardFlowEnabled = $true
            implicitFlowEnabled = $false
            directAccessGrantsEnabled = $false
            serviceAccountsEnabled = $false
            defaultClientScopes = @('basic', 'profile', 'email', 'roles')
            optionalClientScopes = @()
            redirectUris = @($ports | ForEach-Object { "http://localhost:${_}/auth/callback" })
            webOrigins = @()
            attributes = @{
                'pkce.code.challenge.method' = 'S256'
                'post.logout.redirect.uris' = ($ports | ForEach-Object { "http://localhost:${_}/auth/logout-concluido" }) -join '##'
                'backchannel.logout.url' = 'http://localhost:8081/auth/logout-keycloak'
                'backchannel.logout.session.required' = 'true'
            }
            protocolMappers = @($userInfoMappers)
        }
        @{
            clientId = 'springs-admin'
            name = 'Springs administração de contas'
            protocol = 'openid-connect'
            enabled = $true
            publicClient = $false
            clientAuthenticatorType = 'client-secret'
            secret = $Settings.serviceSecret
            standardFlowEnabled = $false
            implicitFlowEnabled = $false
            directAccessGrantsEnabled = $false
            serviceAccountsEnabled = $true
        }
    )
    $realm = @{
        realm = $realmName
        displayName = 'Springs'
        enabled = $true
        sslRequired = 'external'
        registrationAllowed = $true
        registrationEmailAsUsername = $true
        loginWithEmailAllowed = $true
        duplicateEmailsAllowed = $false
        verifyEmail = $false
        resetPasswordAllowed = $false
        bruteForceProtected = $true
        passwordPolicy = 'length(15)'
        loginTheme = 'springs'
        internationalizationEnabled = $true
        supportedLocales = @('pt-BR')
        defaultLocale = 'pt-BR'
        roles = @{ realm = @(@{ name = 'CLIENTE' }, @{ name = 'ADMINISTRADOR' }) }
        groups = @(@{ name = $customerGroup; realmRoles = @('CLIENTE') })
        defaultGroups = @("/$customerGroup")
        clients = $clients
        users = @(@{
            username = 'service-account-springs-admin'
            enabled = $true
            serviceAccountClientId = 'springs-admin'
            clientRoles = @{ 'realm-management' = @('manage-users', 'view-users', 'query-users', 'view-realm') }
        })
    }
    $null = Invoke-RestMethod -Uri $adminRoot -Method Post -Headers $headers `
        -ContentType 'application/json; charset=utf-8' -Body ($realm | ConvertTo-Json -Depth 20)
}

$profileUri = "$realmRoot/users/profile"
$profile = Invoke-RestMethod -Uri $profileUri -Headers $headers
$attributeNames = $commercialAttributes | ForEach-Object { $_.name }
$profile.attributes = @($profile.attributes | Where-Object { $_.name -notin $attributeNames }) + $commercialAttributes
$profile.groups = @($profile.groups | Where-Object { $_.name -ne 'endereco' }) + @(@{
    name = 'endereco'
    displayHeader = '${springsEndereco}'
})
$null = Invoke-RestMethod -Method Put -Uri $profileUri -Headers $headers `
    -ContentType 'application/json; charset=utf-8' -Body ($profile | ConvertTo-Json -Depth 20)

# A API administrativa do Keycloak 26.8.2 exige o escopo e a audiência próprios.
$adminClients = Invoke-RestMethod -Uri "$realmRoot/clients?clientId=springs-admin" -Headers $headers
$adminClient = $adminClients | Where-Object clientId -eq 'springs-admin' | Select-Object -First 1
$clientScopes = Invoke-RestMethod -Uri "$realmRoot/client-scopes" -Headers $headers
$adminScope = $clientScopes | Where-Object name -eq 'kc-admin-api' | Select-Object -First 1
if (-not $adminClient.id -or -not $adminScope.id) {
    throw 'O cliente springs-admin ou o escopo kc-admin-api não foi encontrado.'
}
$null = Invoke-RestMethod -Method Put -Uri "$realmRoot/clients/$($adminClient.id)/default-client-scopes/$($adminScope.id)" -Headers $headers

$serviceToken = Invoke-RestMethod -Method Post -Uri "$BaseUrl/realms/$realmName/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' -Body @{
        grant_type = 'client_credentials'
        client_id = 'springs-admin'
        client_secret = $Settings.serviceSecret
    }
$serviceHeaders = @{ Authorization = "Bearer $($serviceToken.access_token)" }
$roles = foreach ($role in 'CLIENTE', 'ADMINISTRADOR') {
    (Invoke-RestMethod -Uri "$realmRoot/roles/$role" -Headers $serviceHeaders).name
}
Write-Host ("Perfis verificados com a conta de serviço: " + ($roles -join ', ') + '.')
