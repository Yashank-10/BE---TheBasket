# Resets TheBasket demo data.
# Touches only the project container thebasket-postgres-1 (port 5433). Never the office database.
$c = "thebasket-postgres-1"

docker exec -i $c psql -U postgres -d inventory_db -c "DELETE FROM reservations;"
docker exec -i $c psql -U postgres -d inventory_db -c "UPDATE inventory_stock SET quantity = 5, updated_at = now() WHERE sku IN ('KB-100','SLOW-100');"
docker exec -i $c psql -U postgres -d order_db -c "DELETE FROM order_status_history;"
docker exec -i $c psql -U postgres -d order_db -c "DELETE FROM customer_orders;"

Write-Host "Demo data reset: stock is 5, no reservations, no orders."
