# API Testing Examples (Postman/curl)

## 1. Create User

```bash
curl -X POST http://localhost:8080/api/users/create \
  -H "Content-Type: application/json" \
  -d '{
    "username": "testplayer",
    "email": "test@gacha.com"
  }'
```

## 2. Get User

```bash
curl http://localhost:8080/api/users/1
```

## 3. Perform 10-pull

```bash
curl -X POST http://localhost:8080/api/gacha/pull \
  -H "Content-Type: application/json" \
  -d '{
    "userId": 1,
    "count": 10,
    "bannerType": "standard"
  }'
```

## 4. Perform single pull

```bash
curl -X POST http://localhost:8080/api/gacha/pull \
  -H "Content-Type: application/json" \
  -d '{
    "userId": 1,
    "count": 1,
    "bannerType": "standard"
  }'
```

## 5. Get User Collection

```bash
curl http://localhost:8080/api/collection/1
```

## 6. Get User Stats

```bash
curl http://localhost:8080/api/stats/1
```

## 7. Get All Items

```bash
curl http://localhost:8080/api/gacha/items
```

## 8. Simulate 1000 pulls (probability testing)

```bash
curl http://localhost:8080/api/gacha/simulate/1000
```

## Full workflow example:

```bash
# 1. Create user
USER_RESPONSE=$(curl -s -X POST http://localhost:8080/api/users/create \
  -H "Content-Type: application/json" \
  -d '{"username": "player1", "email": "player1@test.com"}')

echo "Created user: $USER_RESPONSE"

# 2. Perform 10-pull
PULL_RESPONSE=$(curl -s -X POST http://localhost:8080/api/gacha/pull \
  -H "Content-Type: application/json" \
  -d '{"userId": 1, "count": 10, "bannerType": "standard"}')

echo "Pull results: $PULL_RESPONSE"

# 3. Check collection
curl -s http://localhost:8080/api/collection/1 | json_pp

# 4. Check stats
curl -s http://localhost:8080/api/stats/1 | json_pp
```
