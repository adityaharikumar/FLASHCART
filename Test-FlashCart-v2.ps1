# Local FlashCart Day 2 and 3 integration checks. Run beside compose.yaml.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$client = [System.Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(25)
$tag = [guid]::NewGuid().ToString('N').Substring(0,12)
$script:passed = 0
$promoted = $false
function Assert-FlashCart($condition, $message) {
    if (!$condition) { throw "FAIL: $message" }
}
function Invoke-FlashCart($verb, $path, $expected, $token = '', $data = $null) {
    $url = "http://127.0.0.1:8080/api/v1/$path"
    if ($path -eq 'health') { $url = 'http://127.0.0.1:8080/actuator/health' }
    $req = [System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::new($verb), $url)
    if ($token) { $req.Headers.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $token) }
    if ($null -ne $data) {
        $json = ConvertTo-Json -InputObject $data -Compress
        $req.Content = [System.Net.Http.StringContent]::new($json,[Text.Encoding]::UTF8,'application/json')
    }
    $response = $null
    try {
        $response = $client.SendAsync($req).GetAwaiter().GetResult()
        $code = [int]$response.StatusCode
        $body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        Assert-FlashCart ($code -eq $expected) "$verb $path expected $expected, received $code. See Spring Boot terminal."
        $script:passed++
        Write-Host "PASS $code $verb $path" -ForegroundColor Green
        $media = [string]$response.Content.Headers.ContentType.MediaType
        if ($path -eq 'health') {
            Write-Host "Health response ($media): $body"
            return (ConvertFrom-Json -InputObject $body)
        }
        if ($code -lt 300 -and $body -and ($media -eq 'application/json' -or $media -like '*+json')) {
            (ConvertFrom-Json -InputObject $body) | ForEach-Object { $_ }
        }
    } finally {
        if ($response) { $response.Dispose() }
        $req.Dispose()
    }
}
function Invoke-FlashCartSql($sql) {
    $result = docker compose exec -T postgres psql -X -U flashcart -d flashcart -v ON_ERROR_STOP=1 -Atq -c $sql
    Assert-FlashCart ($LASTEXITCODE -eq 0 -and "$result" -eq "$adminId") 'Check the local Compose database and test admin ID.'
}
try {
    Assert-FlashCart (Test-Path .\compose.yaml) 'Run from the folder containing compose.yaml.'
    $health = Invoke-FlashCart GET health 200
    Assert-FlashCart ($health.status -eq 'UP') 'Backend health is not UP.'
    Write-Host "Day 2 - authentication and permissions. Run $tag"
    $names = @{firstName='Local';lastName='Tester'}
    $shop = @{email="shop-$tag@example.com";password=[guid]::NewGuid().ToString()}
    $admin = @{email="admin-$tag@example.com";password=[guid]::NewGuid().ToString()}
    Invoke-FlashCart GET users/me 401
    Invoke-FlashCart POST auth/register 400 '' @{}
    $user = Invoke-FlashCart POST auth/register 201 '' ($shop + $names)
    Assert-FlashCart ($user.role -eq 'CUSTOMER') 'Expected a new customer.'
    Invoke-FlashCart POST auth/register 409 '' ($shop + $names)
    Invoke-FlashCart POST auth/login 401 '' @{email=$shop.email;password='IncorrectPassword!'}
    $first = Invoke-FlashCart POST auth/login 200 '' $shop
    $rotated = Invoke-FlashCart POST auth/refresh 200 '' @{refreshToken=$first.refreshToken}
    Invoke-FlashCart POST auth/refresh 401 '' @{refreshToken=$first.refreshToken}
    Invoke-FlashCart GET users/me 401 $first.accessToken
    $s = $rotated.accessToken
    $me = Invoke-FlashCart GET users/me 200 $s
    Assert-FlashCart ($me.email -eq $shop.email) 'Unexpected user profile.'
    Invoke-FlashCart GET admin/dashboard 403 $s
    Invoke-FlashCart GET seller/dashboard 403 $s
    $account = Invoke-FlashCart POST auth/register 201 '' ($admin + $names)
    $adminId = [long]$account.id
    Assert-FlashCart ($adminId -gt 0) 'Missing new admin ID.'
    $where = "id=$adminId AND email='$($admin.email)'"
    $promoted = $true
    Invoke-FlashCartSql "UPDATE users SET role='ADMIN' WHERE $where AND role='CUSTOMER' RETURNING id"
    $a = (Invoke-FlashCart POST auth/login 200 '' $admin).accessToken
    Invoke-FlashCart GET admin/dashboard 200 $a
    Write-Host 'Day 3 - seller, catalogue, inventory and guest search'
    $application = @{shopName="Flash $tag"}
    $sellerId = Invoke-FlashCart POST seller-applications 200 $s $application
    Invoke-FlashCart POST seller-applications 409 $s $application
    $shops = @(Invoke-FlashCart GET admin/sellers 200 $a)
    Assert-FlashCart ($shops.id -contains $sellerId) 'Seller missing from admin list.'
    Invoke-FlashCart PATCH "admin/sellers/${sellerId}?status=APPROVED" 200 $a
    Invoke-FlashCart GET seller/dashboard 200 $s
    $cat = Invoke-FlashCart POST admin/categories 200 $a @{name="Demo $tag"}
    Invoke-FlashCart PUT "admin/categories/$cat" 200 $a @{name="Audio $tag"}
    $categories = @(Invoke-FlashCart GET categories 200)
    Assert-FlashCart ($categories.name -contains "Audio $tag") 'Category rename failed.'
    $item = @{categoryId=$cat;name="Demo $tag";brand='Flash'}
    $productId = Invoke-FlashCart POST seller/products 200 $s $item
    $path = "seller/products/$productId"
    $item.name = "Headphones $tag"
    Invoke-FlashCart PUT $path 200 $s $item
    $mine = @(Invoke-FlashCart GET seller/products 200 $s)
    Assert-FlashCart ($mine.name -contains $item.name) 'Product edit missing.'
    $v = @{sku="FC-$($tag.ToUpperInvariant())";label='Black';pricePaise=99900}
    $vid = Invoke-FlashCart POST "$path/variants" 200 $s $v
    Invoke-FlashCart POST "$path/variants" 409 $s $v
    $v.sku += '-W'
    $v.label = 'White'
    $v.pricePaise = 129900
    $white = Invoke-FlashCart POST "$path/variants" 200 $s $v
    Invoke-FlashCart POST "$path/images" 200 $s @{url='https://example.com/demo.jpg'}
    Invoke-FlashCart POST "$path/stock/$vid" 200 $s @{delta=10}
    Invoke-FlashCart POST "$path/stock/$white" 200 $s @{delta=5}
    Invoke-FlashCart POST "$path/stock/$vid" 400 $s @{delta=0}
    Invoke-FlashCart POST "$path/stock/$vid" 409 $s @{delta=-11}
    $stock = @(Invoke-FlashCart GET admin/inventory 200 $a)
    Assert-FlashCart (($stock | Where-Object variant_id -eq $vid).available -eq 10) 'Stock mismatch.'
    $queue = @(Invoke-FlashCart GET admin/products 200 $a)
    Assert-FlashCart (($queue | Where-Object id -eq $productId).status -eq 'PENDING_APPROVAL') 'Expected pending product.'
    Invoke-FlashCart GET "products/$productId" 404
    Invoke-FlashCart PATCH "admin/products/${productId}?status=ACTIVE" 200 $a
    $found = @(Invoke-FlashCart GET "products?q=$tag&brand=Flash&category=$cat&min=99000&max=100000&sort=cheap&page=0&size=10" 200)
    Assert-FlashCart ($found.Count -eq 1 -and $found[0].id -eq $productId -and $found[0].price_paise -eq 99900) 'Wrong search result.'
    $detail = Invoke-FlashCart GET "products/$productId" 200
    Assert-FlashCart ($detail.variants.Count -eq 2 -and $detail.images.Count -eq 1) 'Missing variants or image.'
    Invoke-FlashCart GET 'products?size=51' 400
    Invoke-FlashCart DELETE $path 200 $s
    Invoke-FlashCart GET "products/$productId" 404
    Invoke-FlashCart POST auth/logout 204 $s
    Invoke-FlashCart GET users/me 401 $s
    Invoke-FlashCart POST auth/logout 204 $a
} finally {
    $client.Dispose()
    if ($promoted) {
        Write-Host "Restoring test account $($admin.email) to CUSTOMER"
        Invoke-FlashCartSql "UPDATE users SET role='CUSTOMER' WHERE $where RETURNING id"
    }
}
Write-Host "PASS - $script:passed HTTP checks and response assertions completed." -ForegroundColor Green
