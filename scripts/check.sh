#!/usr/bin/env bash
URL=http://localhost:8080
U="check-$RANDOM"
P="what is 2 plus $RANDOM"
H='Content-Type: application/json'

echo "1) Validation, expect 400:"
curl -s -o /dev/null -w "%{http_code}\n" -X POST $URL/chat -H "$H" -d '{"message":"hello"}'

echo "2) Real answer, expect provider ollama:"
curl -s -X POST $URL/chat -H "$H" -H "X-User-Id: $U" -d "{\"prompt\":\"$P\"}"; echo

echo "3) Same prompt again, expect SAME id and a fast time:"
curl -s -w "\ntime: %{time_total}s\n" -X POST $URL/chat -H "$H" -H "X-User-Id: $U" -d "{\"prompt\":\"$P\"}"

echo "4) Rate limit, expect 200s then 429s:"
for i in $(seq 1 15); do
  curl -s -o /dev/null -w "%{http_code} " -X POST $URL/chat -H "$H" -H "X-User-Id: rl-$U" -d '{"prompt":"hi"}'
done; echo

echo "5) Usage summary:"
curl -s $URL/usage/summary; echo