#!/usr/bin/env bash
# End-to-end smoke test (docs/04-test-plan.md §5) against a running bookstore-api on PostgreSQL.
#
#   ./mvnw spring-boot:run            # or: java -jar target/bookstore-api-0.0.1-SNAPSHOT.jar
#   scripts/smoke-test.sh             # BASE=http://localhost:8080/api/v1 by default
#
# Requires curl and jq. DB checks use `psql` when it is on PATH, otherwise `docker exec <PG_CONTAINER> psql`.
# Every run registers a new user, so the script can be re-run against the same database.
# Prints "PASS <step>" per step and exits non-zero on the first failure.
set -euo pipefail

BASE=${BASE:-http://localhost:8080/api/v1}
ROOT=${BASE%/api/v1}
PG_HOST=${PG_HOST:-localhost}
PG_PORT=${PG_PORT:-5434}
PG_DB=${PG_DB:-bookworm}
PG_USER=${PG_USER:-bookworm}
PG_PASSWORD=${PG_PASSWORD:-bookworm}
PG_CONTAINER=${PG_CONTAINER:-bookworm-postgres}
ADMIN_EMAIL=${ADMIN_EMAIL:-admin@bookworm.in}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-Admin@123}

for tool in curl jq; do
  command -v "$tool" >/dev/null || { echo "FAIL missing tool: $tool" >&2; exit 2; }
done

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
STATUS=""
BODY=""
CTYPE=""

fail() {
  echo "FAIL $*" >&2
  [[ -n "$BODY" ]] && echo "     last response ($STATUS): $(echo "$BODY" | head -c 600)" >&2
  exit 1
}
pass() { echo "PASS $*"; }

# req METHOD PATH [BODY] [TOKEN]  -> sets STATUS, BODY, CTYPE. PATH is relative to $BASE unless it starts with http.
req() {
  local method=$1 path=$2 body=${3:-} token=${4:-}
  local url=$path
  [[ $url == http* ]] || url="$BASE$path"
  local args=(-s -X "$method" -o "$TMP/body" -D "$TMP/headers" -w '%{http_code}' -H 'Accept: application/json, application/problem+json')
  [[ -n $body ]] && args+=(-H 'Content-Type: application/json' --data "$body")
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  STATUS=$(curl "${args[@]}" "$url") || fail "$method $path: connection error"
  BODY=$(cat "$TMP/body")
  CTYPE=$(grep -i '^content-type:' "$TMP/headers" | tail -1 | cut -d' ' -f2- | tr -d '\r' || true)
}

expect_status() {
  local expected=$1 step=$2
  [[ $STATUS == "$expected" ]] || fail "$step: expected HTTP $expected, got $STATUS"
}

# expect_jq STEP 'jq boolean expression'  (evaluated against the last BODY)
expect_jq() {
  local step=$1 expr=$2
  [[ $(echo "$BODY" | jq -r "$expr") == "true" ]] || fail "$step: expected ($expr)"
}

jqr() { echo "$BODY" | jq -r "$1"; }

if command -v psql >/dev/null; then
  psql_q() { PGPASSWORD=$PG_PASSWORD psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$PG_DB" -At -F'|' -v ON_ERROR_STOP=1 -c "$1"; }
elif command -v docker >/dev/null; then
  psql_q() { docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$PG_DB" -At -F'|' -v ON_ERROR_STOP=1 -c "$1"; }
else
  psql_q() { echo "__NO_PSQL__"; }
fi

# expect_sql STEP "SQL" "expected output (rows joined by newlines, columns by |)"
expect_sql() {
  local step=$1 sql=$2 expected=$3 actual
  BODY=""
  actual=$(psql_q "$sql") || fail "$step: psql error"
  if [[ $actual == "__NO_PSQL__" ]]; then
    echo "SKIP $step (no psql / docker available)"
    return
  fi
  [[ $actual == "$expected" ]] || { fail "$step: SQL returned
$actual
     expected
$expected"; }
  pass "$step"
}

address_json() { # address_json PINCODE CITY LINE1 [makeDefault]
  printf '{"firstName":"Smoke","lastName":"Tester","line1":"%s","city":"%s","state":"Karnataka","pincode":"%s","country":"India","phone":"9876543210","makeDefault":%s}' \
    "$3" "$2" "$1" "${4:-false}"
}

GOOD_CARD='{"card":{"cardNumber":"4111111111111111","nameOnCard":"Smoke Tester","expiry":"08/2029","cvv":"123"}}'
DECLINED_CARD='{"card":{"cardNumber":"4000000000000002","nameOnCard":"Smoke Tester","expiry":"08/2029","cvv":"123"}}'
EMAIL="smoke+$(date +%s)$RANDOM@example.com"
PASSWORD="Smoke1234"

echo "Smoke test against $BASE (user $EMAIL)"

# ---------------------------------------------------------------- guest browsing
req GET "$ROOT/actuator/health"
expect_status 200 S01; expect_jq S01 '.status == "UP"'; pass "S01 GET /actuator/health UP"

req GET /categories
expect_status 200 S02; expect_jq S02 'length >= 23 and (map(.slug) | index("romance") != null)'; pass "S02 GET /categories"

req GET '/books?category=self-help&sort=price_asc'
expect_status 200 S03
expect_jq S03 '.totalElements == 5 and .content[0].price == 129 and .content[1].title == "Joy of Minimalism" and .content[1].price == 149'
JOY_ID=$(jqr '.content[] | select(.slug=="joy-of-minimalism") | .id')
FOCUS_ID=$(jqr '.content[] | select(.slug=="the-art-of-focus") | .id')
pass "S03 GET /books?category=self-help&sort=price_asc (joy=$JOY_ID focus=$FOCUS_ID)"

req GET "/books/$JOY_ID"
expect_status 200 S04; expect_jq S04 '.publisher.name == "ABC Publishers" and .title == "Joy of Minimalism"'
req GET "/books/$JOY_ID/related"; expect_status 200 S04
req GET /sections/bestsellers; expect_status 200 S04; expect_jq S04 'length > 0'
req GET /sections/new-launches; expect_status 200 S04; expect_jq S04 'length > 0'
req GET '/books?q=vanishing'; expect_status 200 S04
EBOOK_ID=$(jqr '.content[] | select(.slug=="the-vanishing-house") | .id')
pass "S04 book detail, related, bestsellers, new launches"

# ---------------------------------------------------------------- account
req POST /auth/register "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\",\"firstName\":\"Smoke\",\"lastName\":\"Tester\"}"
expect_status 201 S05; expect_jq S05 '.user.role == "CUSTOMER" and (.accessToken | length > 20)'
TOKEN=$(jqr .accessToken); USER_ID=$(jqr .user.id)
pass "S05 POST /auth/register (user id $USER_ID)"

req PUT /auth/me '{"firstName":"Smoke","lastName":"Tester","phone":"9123456780"}' "$TOKEN"
expect_status 200 S05b; expect_jq S05b '.phone == "+919123456780"'; pass "S05b PUT /auth/me (phone)"

req GET /wallet "" "$TOKEN"
expect_status 200 S06; expect_jq S06 '.giftPoints == 50 and .balance == 0'; pass "S06 GET /wallet (50 welcome points)"

req POST /addresses "$(address_json 560034 Bengaluru '12 Koramangala 5th Block' true)" "$TOKEN"
expect_status 201 S07; expect_jq S07 '.isDefault == true'; ADDR_ID=$(jqr .id)
req POST /addresses "$(address_json 560001 Bengaluru '1 MG Road')" "$TOKEN"
expect_status 201 S07; ADDR2_ID=$(jqr .id)
req POST /addresses "$(address_json 400001 Mumbai '7 Marine Drive')" "$TOKEN"
expect_status 201 S07; ADDR3_ID=$(jqr .id); expect_jq S07 '.isDefault == false'
req PUT "/addresses/$ADDR2_ID" "$(address_json 560001 Bengaluru '2 MG Road Updated')" "$TOKEN"
expect_status 200 S07; expect_jq S07 '.line1 == "2 MG Road Updated"'
req POST /addresses "$(address_json 110001 Delhi 'Temp Address')" "$TOKEN"
expect_status 201 S07; TMP_ADDR_ID=$(jqr .id)
req DELETE "/addresses/$TMP_ADDR_ID" "" "$TOKEN"; expect_status 204 S07
req GET /addresses "" "$TOKEN"; expect_status 200 S07; expect_jq S07 'length == 3'
pass "S07 POST/PUT/DELETE /addresses (default $ADDR_ID)"

# ---------------------------------------------------------------- wishlist + cart
req POST /wishlist "{\"bookId\":$EBOOK_ID}" "$TOKEN"; expect_status 201 S08a
req GET /wishlist "" "$TOKEN"; expect_status 200 S08a; expect_jq S08a 'length == 1'
req DELETE "/wishlist/$EBOOK_ID" "" "$TOKEN"; expect_status 204 S08a
req POST /wishlist "{\"bookId\":$FOCUS_ID}" "$TOKEN"; expect_status 201 S08a
pass "S08a POST/GET/DELETE /wishlist"

req POST /cart/items "{\"bookId\":$JOY_ID,\"quantity\":1}" "$TOKEN"; expect_status 200 S08
req POST /cart/items "{\"bookId\":$FOCUS_ID,\"quantity\":1}" "$TOKEN"; expect_status 200 S08
req POST /cart/items "{\"bookId\":$EBOOK_ID,\"quantity\":1}" "$TOKEN"; expect_status 200 S08
req PUT "/cart/items/$JOY_ID" '{"quantity":3}' "$TOKEN"; expect_status 200 S08; expect_jq S08 '.totalQuantity == 5'
req PUT "/cart/items/$JOY_ID" '{"quantity":1}' "$TOKEN"; expect_status 200 S08
req DELETE "/cart/items/$EBOOK_ID" "" "$TOKEN"; expect_status 200 S08
req GET /cart "" "$TOKEN"
expect_status 200 S08; expect_jq S08 '.summary.subtotal == 548 and .totalQuantity == 2'
pass "S08 cart add/update/remove; subtotal 548"

req POST /coupons/validate '{"code":"WELCOME100"}' "$TOKEN"
expect_status 200 S09; expect_jq S09 '.valid == true and .discountAmount == 100'; pass "S09 POST /coupons/validate WELCOME100"

CHECKOUT="{\"addressId\":$ADDR_ID,\"couponCode\":\"WELCOME100\",\"redeemPoints\":50}"
req POST /checkout/preview "$CHECKOUT" "$TOKEN"
expect_status 200 S10; expect_jq S10 '.priceSummary.totalAmount == 417.9 and .shippingZone == "LOCAL"'
pass "S10 POST /checkout/preview total 417.90"

req POST /orders "$CHECKOUT" "$TOKEN"
expect_status 201 S11; expect_jq S11 '.status == "PENDING_PAYMENT" and .priceSummary.totalAmount == 417.9'
ORDER_ID=$(jqr .id); ORDER_NUMBER=$(jqr .orderNumber)
pass "S11 POST /orders ($ORDER_NUMBER)"

req GET /cart/count "" "$TOKEN"
expect_status 200 S12; expect_jq S12 '.totalQuantity == 0'; pass "S12 GET /cart/count = 0"

req PATCH "/orders/$ORDER_ID/address" "{\"addressId\":$ADDR2_ID}" "$TOKEN"
expect_status 200 S12b; expect_jq S12b '.shippingAddress.pincode == "560001" and .priceSummary.totalAmount == 417.9'
pass "S12b PATCH /orders/{id}/address while PENDING_PAYMENT"

# ---------------------------------------------------------------- payment
req POST /payments "{\"orderId\":$ORDER_ID,\"method\":\"CREDIT_CARD\"}" "$TOKEN"
expect_status 201 S13; expect_jq S13 '.status == "INITIATED" and .amount == 417.9'; PAY1=$(jqr .id)
req POST "/payments/$PAY1/complete" "$DECLINED_CARD" "$TOKEN"
expect_status 200 S13; expect_jq S13 '.status == "FAILED"'; pass "S13 declined card -> FAILED"

req POST /payments "{\"orderId\":$ORDER_ID,\"method\":\"CREDIT_CARD\"}" "$TOKEN"
expect_status 201 S14; PAY2=$(jqr .id)
req POST "/payments/$PAY2/complete" "$GOOD_CARD" "$TOKEN"
expect_status 200 S14; expect_jq S14 '.status == "SUCCESS" and .maskedCard == "XXXX-XXXX-XXXX-1111"'
pass "S14 good card -> SUCCESS"

req GET "/orders/$ORDER_ID" "" "$TOKEN"; expect_status 200 S15; expect_jq S15 '.status == "CONFIRMED" and .pointsEarned == 4'
req GET "/orders/$ORDER_ID/confirmation" "" "$TOKEN"
expect_status 200 S15; expect_jq S15 '.message == "Your purchase of the following reads is successful" and (.items | length) == 2'
req GET "/orders/$ORDER_ID/shipments" "" "$TOKEN"
expect_status 200 S15; expect_jq S15 'length == 1 and .[0].type == "FORWARD" and .[0].status == "CREATED" and .[0].destinationPincode == "560001"'
pass "S15 order CONFIRMED, confirmation message, FORWARD shipment CREATED"

# Free delivery (548 >= 499) in every zone, so a confirmed order may move to a NATIONAL address;
# the forward shipment must follow (destination pincode, zone, ETA).
req PATCH "/orders/$ORDER_ID/address" "{\"addressId\":$ADDR3_ID}" "$TOKEN"
expect_status 200 S15b; expect_jq S15b '.shippingZone == "NATIONAL" and .shippingAddress.pincode == "400001"'
ORDER_ETA=$(jqr .estimatedDeliveryDate)
req GET "/orders/$ORDER_ID/shipments" "" "$TOKEN"
expect_status 200 S15b
expect_jq S15b ".[0].destinationPincode == \"400001\" and .[0].zone == \"NATIONAL\" and .[0].estimatedDeliveryDate == \"$ORDER_ETA\""
TRACKING=$(jqr '.[0].trackingNumber')
req GET "/shipments/track/$TRACKING" "" "$TOKEN"; expect_status 200 S15b
pass "S15b PATCH address after confirmation updates the shipment ($TRACKING)"

req GET /wallet "" "$TOKEN"
expect_status 200 S16; expect_jq S16 '.giftPoints == 4'; pass "S16 wallet giftPoints = 4"

req POST "/books/$JOY_ID/reviews" '{"rating":5,"comment":"Great smoke test read"}' "$TOKEN"
expect_status 201 S17; expect_jq S17 '.verifiedPurchase == true'; REVIEW_ID=$(jqr .id)
req PUT "/reviews/$REVIEW_ID" '{"rating":4,"comment":"Great smoke test read, edited"}' "$TOKEN"
expect_status 200 S17; expect_jq S17 '.rating == 4'
pass "S17 POST/PUT review (verified purchase)"

# ---------------------------------------------------------------- admin fulfilment + return
req POST /auth/login "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
expect_status 200 S18; ADMIN_TOKEN=$(jqr .accessToken)
req PATCH "/admin/orders/$ORDER_ID/status" '{"status":"SHIPPED","note":"smoke"}' "$ADMIN_TOKEN"
expect_status 200 S18; expect_jq S18 '.status == "SHIPPED"'
req PATCH "/admin/orders/$ORDER_ID/status" '{"status":"DELIVERED"}' "$ADMIN_TOKEN"
expect_status 200 S18; expect_jq S18 '.status == "DELIVERED"'
req GET "/orders/$ORDER_ID/shipments" "" "$TOKEN"; expect_jq S18 '.[0].status == "DELIVERED"'
req GET "/admin/orders?status=DELIVERED" "" "$ADMIN_TOKEN"; expect_status 200 S18
pass "S18 admin SHIPPED -> DELIVERED; shipment DELIVERED"

req POST "/orders/$ORDER_ID/return" '{"reason":"Changed my mind"}' "$TOKEN"
expect_status 200 S19; expect_jq S19 '.status == "RETURN_REQUESTED"'
req PATCH "/admin/orders/$ORDER_ID/status" '{"status":"RETURNED"}' "$ADMIN_TOKEN"
expect_status 200 S19; expect_jq S19 '.status == "RETURNED"'
req GET "/orders/$ORDER_ID/payments" "" "$TOKEN"
expect_status 200 S19; expect_jq S19 '.[0].status == "REFUNDED" and .[0].refunds[0].amount == 417.9 and .[1].status == "FAILED"'
pass "S19 return -> RETURNED; payment REFUNDED"

req GET /wallet "" "$TOKEN"
expect_status 200 S20; expect_jq S20 '.giftPoints == 50'; pass "S20 wallet giftPoints = 50 (restored 50, reversed 4)"

req POST "/orders/$ORDER_ID/buy-again" "" "$TOKEN"
expect_status 200 S21; expect_jq S21 '(.addedBookIds | length) == 2'; pass "S21 POST /orders/{id}/buy-again"
req DELETE /cart "" "$TOKEN"; expect_status 204 S21b
req GET /cart/count "" "$TOKEN"; expect_jq S21b '.totalQuantity == 0'; pass "S21b DELETE /cart"

# ---------------------------------------------------------------- negative checks
req GET /admin/stores "" "$TOKEN"
expect_status 403 S22; expect_jq S22 '.code == "FORBIDDEN"'; pass "S22 customer on /admin/stores -> 403"

req GET /books/999999
expect_status 404 S23; expect_jq S23 '.code == "NOT_FOUND"'
[[ $CTYPE == application/problem+json* ]] || fail "S23: content-type $CTYPE"
pass "S23 GET /books/999999 -> 404 problem+json"

req POST /auth/logout "" "$TOKEN"; expect_status 204 S24
req GET /auth/me "" "$TOKEN"; expect_status 401 S24; expect_jq S24 '.code == "TOKEN_REVOKED"'
pass "S24 logout -> token revoked"

# ---------------------------------------------------------------- database verification
echo "DB checks (order $ORDER_NUMBER)"
expect_sql "D01 order row: RETURNED, 548/100/50/19.90/0/417.90, 4 points, NATIONAL 400001" "SELECT status, subtotal, coupon_discount, points_redeemed, tax_amount, delivery_charge, total_amount, points_earned, shipping_zone, ship_pincode
  FROM orders WHERE order_number = '$ORDER_NUMBER'" "RETURNED|548.00|100.00|50|19.90|0.00|417.90|4|NATIONAL|400001"
expect_sql "D02 order_status_history: 6 transitions" "SELECT string_agg(coalesce(from_status,'-') || '>' || to_status, ',' ORDER BY h.id) FROM order_status_history h
  JOIN orders o ON o.id = h.order_id WHERE o.order_number = '$ORDER_NUMBER'" \
  "->PENDING_PAYMENT,PENDING_PAYMENT>CONFIRMED,CONFIRMED>SHIPPED,SHIPPED>DELIVERED,DELIVERED>RETURN_REQUESTED,RETURN_REQUESTED>RETURNED"
expect_sql "D03 payments: FAILED + REFUNDED, masked card only" "SELECT payment_method, status, coalesce(masked_card,''), coalesce(card_last4,'') FROM payments WHERE order_id = $ORDER_ID ORDER BY id" \
  "CREDIT_CARD|FAILED|XXXX-XXXX-XXXX-0002|0002
CREDIT_CARD|REFUNDED|XXXX-XXXX-XXXX-1111|1111"
expect_sql "D04 no full card number stored anywhere in payments" "SELECT count(*) FROM payments p WHERE p::text LIKE '%4111111111111111%' OR p::text LIKE '%4000000000000002%'" "0"
expect_sql "D05 refund ORIGINAL_METHOD 417.90" "SELECT destination, amount FROM refunds WHERE order_id = $ORDER_ID" "ORIGINAL_METHOD|417.90"
expect_sql "D06 shipments: FORWARD + RETURN DELIVERED to 400001/NATIONAL" "SELECT shipment_type, status, destination_pincode, zone FROM shipments WHERE order_id = $ORDER_ID ORDER BY id" \
  "FORWARD|DELIVERED|400001|NATIONAL
RETURN|DELIVERED|400001|NATIONAL"
expect_sql "D07 gift-point ledger WELCOME_BONUS/REDEEM/EARN/RESTORE/REVERSAL" "SELECT string_agg(g.txn_type || ':' || g.points || ':' || g.balance_after, ',' ORDER BY g.id) FROM gift_point_transactions g
  JOIN wallets w ON w.id = g.wallet_id JOIN users u ON u.id = w.user_id WHERE u.email = '$EMAIL'" \
  "WELCOME_BONUS:50:50,REDEEM:-50:0,EARN:4:4,RESTORE:50:54,REVERSAL:-4:50"
expect_sql "D08 coupon redemption kept after return" "SELECT count(*) FROM coupon_redemptions r JOIN orders o ON o.id = r.order_id WHERE o.order_number = '$ORDER_NUMBER'" "1"
expect_sql "D09 profile phone persisted" "SELECT phone FROM users WHERE email = '$EMAIL'" "9123456780"
expect_sql "D10 addresses persisted (PUT applied, DELETE removed)" "SELECT string_agg(pincode || ':' || line1 || ':' || is_default, ',' ORDER BY id) FROM addresses WHERE user_id = $USER_ID" \
  "560034:12 Koramangala 5th Block:true,560001:2 MG Road Updated:false,400001:7 Marine Drive:false"
expect_sql "D11 review persisted (PUT applied, verified purchase)" "SELECT rating, review_text, verified_purchase FROM reviews WHERE id = $REVIEW_ID" "4|Great smoke test read, edited|t"
expect_sql "D12 wishlist persisted (DELETE applied)" "SELECT count(*) FROM wishlist_items WHERE user_id = $USER_ID" "1"
expect_sql "D13 cart emptied by DELETE /cart" "SELECT count(*) FROM cart_items ci JOIN carts c ON c.id = ci.cart_id WHERE c.user_id = $USER_ID" "0"
expect_sql "D14 logout persisted a revoked token" "SELECT count(*) FROM revoked_tokens WHERE user_id = $USER_ID" "1"
expect_sql "D15 seed books not duplicated" "SELECT count(*) FROM books WHERE isbn LIKE '978-93-90001-%'" "26"

echo "SMOKE TEST PASSED ($ORDER_NUMBER)"
