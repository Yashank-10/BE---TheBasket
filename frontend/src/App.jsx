import { useCallback, useEffect, useMemo, useState } from 'react';
import { apiRequest, formatDate, skuPattern, uuidPattern } from './api.js';

const navigation = [
  { id: 'orders', label: 'Orders', icon: '↗' },
  { id: 'create', label: 'New order', icon: '+' },
  { id: 'inventory', label: 'Inventory', icon: '▦' },
  { id: 'reservations', label: 'Reservations', icon: '◷' },
];

function readSavedCustomer() {
  try {
    return window.localStorage.getItem('thebasket.customerId') || '';
  } catch {
    return '';
  }
}

function getErrorText(error) {
  const prefix = error.status ? `${error.status}${error.code ? ` · ${error.code}` : ''}: ` : '';
  return `${prefix}${error.message}`;
}

function App() {
  const savedCustomer = useMemo(readSavedCustomer, []);
  const [customerDraft, setCustomerDraft] = useState(savedCustomer);
  const [customerId, setCustomerId] = useState(savedCustomer);
  const [activePage, setActivePage] = useState('orders');
  const [orders, setOrders] = useState([]);
  const [orderPage, setOrderPage] = useState(0);
  const [orderSize] = useState(20);
  const [orderTotal, setOrderTotal] = useState(0);
  const [orderPages, setOrderPages] = useState(0);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [ordersError, setOrdersError] = useState('');
  const [stockBySku, setStockBySku] = useState({});
  const [stockLoading, setStockLoading] = useState({});

  const loadOrders = useCallback(async (page = 0) => {
    if (!customerId) return false;
    setOrdersLoading(true);
    setOrdersError('');
    try {
      const result = await apiRequest(`/api/orders?page=${page}&size=${orderSize}`, { customerId });
      setOrders(result.content);
      setOrderPage(result.page);
      setOrderTotal(result.totalElements);
      setOrderPages(result.totalPages);
      return true;
    } catch (error) {
      setOrdersError(getErrorText(error));
      return false;
    } finally {
      setOrdersLoading(false);
    }
  }, [customerId, orderSize]);

  useEffect(() => {
    setOrders([]);
    setOrderTotal(0);
    setOrderPages(0);
    if (customerId) loadOrders(0);
  }, [customerId, loadOrders]);

  const loadStock = useCallback(async (sku) => {
    const cleanSku = sku.trim();
    if (!skuPattern.test(cleanSku)) {
      throw new Error('Use 1–50 uppercase letters, digits, or hyphens for the SKU.');
    }
    setStockLoading((current) => ({ ...current, [cleanSku]: true }));
    try {
      const result = await apiRequest(`/api/inventory/${encodeURIComponent(cleanSku)}`);
      setStockBySku((current) => ({ ...current, [result.sku]: result }));
      return result;
    } finally {
      setStockLoading((current) => ({ ...current, [cleanSku]: false }));
    }
  }, []);

  const saveCustomer = (event) => {
    event.preventDefault();
    const cleanId = customerDraft.trim();
    if (!cleanId || cleanId.length > 100) return;
    try {
      window.localStorage.setItem('thebasket.customerId', cleanId);
    } catch {
      // The active customer still works for this session if storage is unavailable.
    }
    setCustomerId(cleanId);
  };

  const afterOrderCreated = async (sku) => {
    const [ordersRefreshed, stockResult] = await Promise.allSettled([loadOrders(0), loadStock(sku)]);
    const refreshErrors = [];
    if (ordersRefreshed.status === 'fulfilled' && !ordersRefreshed.value) refreshErrors.push('The orders list could not be refreshed.');
    if (stockResult.status === 'rejected') refreshErrors.push(`Stock refresh failed: ${stockResult.reason.message}`);
    return refreshErrors;
  };

  const afterReservation = async (sku) => {
    const refreshes = [loadStock(sku)];
    if (customerId) refreshes.push(loadOrders(0));
    const results = await Promise.allSettled(refreshes);
    const refreshErrors = [];
    const stockResult = results[0];
    if (customerId && results[1].status === 'fulfilled' && !results[1].value) refreshErrors.push('The orders list could not be refreshed.');
    if (stockResult.status === 'rejected') refreshErrors.push(`Stock refresh failed: ${stockResult.reason.message}`);
    return refreshErrors;
  };

  const updateStock = (stock) => {
    setStockBySku((current) => ({ ...current, [stock.sku]: stock }));
  };
  const activeLabel = navigation.find((item) => item.id === activePage)?.label
    || (activePage.startsWith('order:') ? 'Order details' : '');

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#" onClick={(event) => event.preventDefault()} aria-label="TheBasket home">
          <span className="brand-mark">b</span>
          <span className="brand-name">thebasket<span>.</span></span>
        </a>
        <div className="sidebar-label">WORKSPACE</div>
        <nav className="side-nav" aria-label="Main navigation">
          {navigation.map((item) => (
            <button
              className={`nav-item ${activePage === item.id ? 'active' : ''}`}
              key={item.id}
              onClick={() => setActivePage(item.id)}
              type="button"
            >
              <span className="nav-icon">{item.icon}</span>
              <span>{item.label}</span>
              {item.id === 'orders' && orderTotal > 0 && <span className="nav-count">{orderTotal}</span>}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <span className="online-dot" />
          <div>
            <strong>Local workspace</strong>
            <small>Development environment</small>
          </div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="mobile-brand">
            <span className="brand-mark">b</span>
            <span className="brand-name">thebasket<span>.</span></span>
          </div>
          <div className="breadcrumb"><span>Operations</span><span className="crumb-slash">/</span><strong>{activeLabel}</strong></div>
          <form className="customer-form" onSubmit={saveCustomer}>
            <label htmlFor="customer-id">Customer context</label>
            <input
              id="customer-id"
              maxLength={100}
              onChange={(event) => setCustomerDraft(event.target.value)}
              placeholder="Enter customer ID"
              value={customerDraft}
            />
            <button className="button button-dark button-small" disabled={!customerDraft.trim()} type="submit">
              {customerDraft.trim() === customerId ? 'Active' : 'Apply'}
            </button>
          </form>
        </header>

        <div className="content-wrap">
          {!customerId && activePage !== 'inventory' && activePage !== 'reservations' && (
            <div className="notice notice-info">
              <span className="notice-symbol">i</span>
              <div><strong>Set a customer context to continue</strong><p>Enter a customer ID in the top bar. Order requests use it as the required <code>X-Customer-Id</code> header.</p></div>
            </div>
          )}

          {activePage === 'orders' && (
            <OrdersScreen
              customerId={customerId}
              error={ordersError}
              loading={ordersLoading}
              onOpenOrder={(id) => setActivePage(`order:${id}`)}
              onRefresh={() => loadOrders(orderPage)}
              onSelectOrder={(id) => setActivePage(`order:${id}`)}
              onPageChange={loadOrders}
              orders={orders}
              page={orderPage}
              pages={orderPages}
              total={orderTotal}
            />
          )}
          {activePage === 'create' && (
            <CreateOrderScreen
              customerId={customerId}
              onCreated={afterOrderCreated}
              onGoOrders={() => setActivePage('orders')}
              onLoadStock={loadStock}
              stockBySku={stockBySku}
            />
          )}
          {activePage === 'inventory' && (
            <InventoryScreen
              loading={stockLoading}
              onLoadStock={loadStock}
              onUpdateStock={updateStock}
              stockItems={Object.values(stockBySku).sort((a, b) => a.sku.localeCompare(b.sku))}
            />
          )}
          {activePage === 'reservations' && <ReservationsScreen onReservation={afterReservation} />}
          {activePage.startsWith('order:') && (
            <OrderDetailScreen
              customerId={customerId}
              onBack={() => setActivePage('orders')}
              orderId={activePage.slice('order:'.length)}
            />
          )}
        </div>
      </main>
    </div>
  );
}

function PageHeading({ eyebrow, title, description, action }) {
  return (
    <div className="page-heading">
      <div>
        <div className="eyebrow">{eyebrow}</div>
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {action && <div className="heading-action">{action}</div>}
    </div>
  );
}

function ErrorBanner({ children }) {
  if (!children) return null;
  return <div className="notice notice-error" role="alert"><span className="notice-symbol">!</span><div><strong>Request failed</strong><p>{children}</p></div></div>;
}

function StatusBadge({ status }) {
  const className = String(status || '').toLowerCase().replaceAll('_', '-');
  return <span className={`status-badge status-${className}`}>{String(status || 'Unknown').replaceAll('_', ' ')}</span>;
}

function EmptyState({ icon = '◌', title, description }) {
  return <div className="empty-state"><span className="empty-icon">{icon}</span><strong>{title}</strong><p>{description}</p></div>;
}

function OrdersScreen({ customerId, error, loading, onRefresh, onSelectOrder, onPageChange, orders, page, pages, total }) {
  return (
    <>
      <PageHeading
        action={<button className="button button-light" onClick={onRefresh} disabled={!customerId || loading} type="button"><span className="button-icon">↻</span> Refresh</button>}
        description="Track reservations and follow every order through its latest status."
        eyebrow="ORDER MANAGEMENT"
        title="Orders"
      />
      {customerId && <ErrorBanner>{error}</ErrorBanner>}
      <section className="panel">
        <div className="panel-head">
          <div><h2>All orders</h2><p>{total} {total === 1 ? 'order' : 'orders'} for this customer</p></div>
          <div className="panel-meta">{loading ? <span className="inline-loading"><span className="spinner" /> Loading orders</span> : `Page ${page + 1} of ${Math.max(pages, 1)}`}</div>
        </div>
        {!customerId ? (
          <EmptyState icon="⌁" title="Customer context required" description="Set a customer ID in the top bar to load its orders." />
        ) : loading && orders.length === 0 ? (
          <div className="loading-block"><span className="spinner spinner-large" /><span>Loading orders…</span></div>
        ) : orders.length === 0 ? (
          <EmptyState icon="↗" title="No orders yet" description="When this customer places an order, it will appear here." />
        ) : (
          <>
            <div className="table-scroll">
              <table>
                <thead><tr><th>ORDER</th><th>SKU</th><th>QUANTITY</th><th>STATUS</th><th>CREATED</th><th /></tr></thead>
                <tbody>
                  {orders.map((order) => (
                    <tr key={order.id}>
                      <td><button className="link-button mono" onClick={() => onSelectOrder(order.id)} type="button">{order.id.slice(0, 8)}…</button></td>
                      <td><span className="sku-chip">{order.sku}</span></td>
                      <td>{order.quantity}</td>
                      <td><StatusBadge status={order.status} /></td>
                      <td className="muted-cell">{formatDate(order.createdAt)}</td>
                      <td><button className="row-action" aria-label={`View order ${order.id}`} onClick={() => onSelectOrder(order.id)} type="button">→</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="pagination">
              <span>Showing {page * 20 + 1}–{Math.min((page + 1) * 20, total)} of {total}</span>
              <div><button className="button button-light button-small" disabled={page === 0 || loading} onClick={() => onPageChange(page - 1)} type="button">Previous</button><button className="button button-light button-small" disabled={page + 1 >= pages || loading} onClick={() => onPageChange(page + 1)} type="button">Next</button></div>
            </div>
          </>
        )}
      </section>
      <p className="footnote"><span className="online-dot" /> Orders are automatically reserved against inventory when submitted.</p>
    </>
  );
}

function CreateOrderScreen({ customerId, onCreated, onGoOrders, onLoadStock, stockBySku }) {
  const [sku, setSku] = useState('');
  const [quantity, setQuantity] = useState('1');
  const [stockPreview, setStockPreview] = useState(null);
  const [checking, setChecking] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [refreshWarning, setRefreshWarning] = useState('');
  const [createdOrder, setCreatedOrder] = useState(null);

  const cleanSku = sku.trim();
  const quantityNumber = Number(quantity);
  const validation = !cleanSku
    ? 'SKU is required.'
    : !skuPattern.test(cleanSku)
      ? 'Use 1–50 uppercase letters, digits, or hyphens.'
      : !Number.isInteger(quantityNumber) || quantityNumber < 1 || quantityNumber > 20
        ? 'Quantity must be a whole number from 1 to 20.'
        : '';

  const checkStock = async () => {
    if (!skuPattern.test(cleanSku)) {
      setError('Use 1–50 uppercase letters, digits, or hyphens for the SKU.');
      return;
    }
    setChecking(true);
    setError('');
    setRefreshWarning('');
    try {
      setStockPreview(await onLoadStock(cleanSku));
    } catch (requestError) {
      setError(getErrorText(requestError));
      setStockPreview(null);
    } finally {
      setChecking(false);
    }
  };

  const submit = async (event) => {
    event.preventDefault();
    setError('');
    setRefreshWarning('');
    setCreatedOrder(null);
    if (!customerId) {
      setError('Set a customer ID in the top bar before placing an order.');
      return;
    }
    if (validation) {
      setError(validation);
      return;
    }
    setSubmitting(true);
    try {
      const result = await apiRequest('/api/orders', {
        method: 'POST',
        customerId,
        body: JSON.stringify({ sku: cleanSku, quantity: quantityNumber }),
      });
      setCreatedOrder(result);
      const currentStock = stockBySku[cleanSku] || stockPreview;
      if (currentStock) setStockPreview({ ...currentStock, quantity: Math.max(0, currentStock.quantity - quantityNumber) });
      const refreshErrors = await onCreated(cleanSku);
      if (refreshErrors.length) setRefreshWarning(refreshErrors.join(' '));
    } catch (requestError) {
      setError(getErrorText(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeading description="Orders are reserved automatically by the inventory service." eyebrow="ORDER MANAGEMENT" title="Create an order" />
      <div className="form-layout">
        <section className="panel form-panel">
          <div className="panel-head"><div><h2>Order details</h2><p>Enter the SKU and quantity requested.</p></div><span className="step-number">01</span></div>
          <form className="stack-form" onSubmit={submit} noValidate>
            <div className="field">
              <label htmlFor="order-sku">SKU <span className="required">*</span></label>
              <div className="input-with-action">
                <input id="order-sku" autoComplete="off" maxLength={50} onChange={(event) => { setSku(event.target.value); setStockPreview(null); setCreatedOrder(null); }} placeholder="e.g. KB-100" value={sku} />
                <button className="button button-light button-small" disabled={checking || !skuPattern.test(cleanSku)} onClick={checkStock} type="button">{checking ? <span className="spinner" /> : 'Check stock'}</button>
              </div>
              <span className="field-help">Uppercase letters, digits, and hyphens; up to 50 characters.</span>
            </div>
            <div className="field quantity-field">
              <label htmlFor="order-quantity">Quantity <span className="required">*</span></label>
              <input id="order-quantity" max="20" min="1" onChange={(event) => { setQuantity(event.target.value); setCreatedOrder(null); }} type="number" value={quantity} />
              <span className="field-help">Between 1 and 20 units.</span>
            </div>
            {!customerId && <div className="inline-warning">Set and apply a customer ID in the top bar to submit this order.</div>}
            <ErrorBanner>{error}</ErrorBanner>
            <button className="button button-primary submit-button" disabled={submitting || !customerId} type="submit">
              {submitting ? <><span className="spinner spinner-light" /> Placing order…</> : <>Place order <span>→</span></>}
            </button>
          </form>
        </section>

        <aside className="side-column">
          <section className="panel stock-preview">
            <div className="panel-kicker">LIVE INVENTORY CHECK</div>
            {stockPreview ? (
              <>
                <div className="stock-preview-sku">{stockPreview.sku}</div>
                <div className="stock-number">{stockPreview.quantity}<small> units available</small></div>
                <div className="stock-updated">Updated {formatDate(stockPreview.updatedAt)}</div>
                {Number.isInteger(quantityNumber) && quantityNumber > stockPreview.quantity && <div className="inline-warning">Requested quantity is above current stock. The order may be rejected.</div>}
              </>
            ) : (
              <div className="preview-empty"><span className="preview-symbol">▦</span><strong>Check before you order</strong><p>Look up live stock for the entered SKU. Only existing SKUs are orderable.</p></div>
            )}
          </section>
          <section className="tip-card"><span className="tip-icon">↗</span><div><strong>One connected flow</strong><p>Submitting creates an order and automatically requests an inventory reservation. Stock is not reserved twice.</p></div></section>
        </aside>
      </div>
      {createdOrder && (
        <section className="panel success-panel">
          <div className="success-icon">✓</div>
          <div className="success-content">
            <div className="eyebrow">ORDER CREATED</div>
            <h2>Order submitted successfully</h2>
            <p className="mono">{createdOrder.id}</p>
            <div className="success-details"><span><strong>{createdOrder.sku}</strong> · {createdOrder.quantity} units</span><StatusBadge status={createdOrder.status} /></div>
            {createdOrder.status === 'PENDING_RESERVATION' && <p className="pending-copy">Inventory is still resolving this reservation. Refresh the order list to see its updated status.</p>}
          </div>
          <button className="button button-light" onClick={onGoOrders} type="button">View orders <span>→</span></button>
        </section>
      )}
      {refreshWarning && <div className="notice notice-warning refresh-warning"><span className="notice-symbol">!</span><div><strong>Order created; some views may be stale</strong><p>{refreshWarning}</p></div></div>}
    </>
  );
}

function InventoryScreen({ loading, onLoadStock, onUpdateStock, stockItems }) {
  const [sku, setSku] = useState('');
  const [checking, setChecking] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [replenishQuantities, setReplenishQuantities] = useState({});
  const [replenishing, setReplenishing] = useState({});

  const checkSku = async (event) => {
    event.preventDefault();
    setError('');
    setSuccess('');
    setChecking(true);
    try {
      await onLoadStock(sku);
      setSuccess(`Loaded current stock for ${sku.trim()}.`);
    } catch (requestError) {
      setError(getErrorText(requestError));
    } finally {
      setChecking(false);
    }
  };

  const replenish = async (item) => {
    const quantity = Number(replenishQuantities[item.sku]);
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > 10000) {
      setError(`Replenishment for ${item.sku} must be a whole number from 1 to 10,000.`);
      return;
    }
    setError('');
    setSuccess('');
    setReplenishing((current) => ({ ...current, [item.sku]: true }));
    try {
      const updated = await apiRequest(`/api/inventory/${encodeURIComponent(item.sku)}/replenishments`, {
        method: 'POST',
        body: JSON.stringify({ quantity }),
      });
      onUpdateStock(updated);
      setSuccess(`Added ${quantity} units to ${item.sku}.`);
      setReplenishQuantities((current) => ({ ...current, [item.sku]: '' }));
    } catch (requestError) {
      setError(getErrorText(requestError));
    } finally {
      setReplenishing((current) => ({ ...current, [item.sku]: false }));
    }
  };

  return (
    <>
      <PageHeading description="Look up live stock and replenish existing SKUs." eyebrow="INVENTORY CONTROL" title="Inventory" />
      <section className="panel lookup-panel">
        <div className="lookup-copy"><span className="lookup-icon">⌕</span><div><h2>Look up a SKU</h2><p>There is no catalog/list API; stock appears here after a successful lookup.</p></div></div>
        <form className="lookup-form" onSubmit={checkSku}>
          <input aria-label="SKU to look up" maxLength={50} onChange={(event) => setSku(event.target.value)} placeholder="Enter SKU, e.g. KB-100" value={sku} />
          <button className="button button-dark" disabled={checking || !skuPattern.test(sku.trim())} type="submit">{checking ? <><span className="spinner spinner-light" /> Checking…</> : 'Look up stock'}</button>
        </form>
      </section>
      <ErrorBanner>{error}</ErrorBanner>
      {success && <div className="notice notice-success"><span className="notice-symbol">✓</span><div><strong>Done</strong><p>{success}</p></div></div>}
      <section className="panel">
        <div className="panel-head"><div><h2>Tracked SKUs</h2><p>{stockItems.length} {stockItems.length === 1 ? 'SKU loaded' : 'SKUs loaded'} from the inventory API</p></div><span className="live-tag"><span className="online-dot" /> LIVE DATA</span></div>
        {stockItems.length === 0 ? (
          <EmptyState icon="▦" title="No stock loaded yet" description="Look up a SKU above to load its current quantity from the backend." />
        ) : (
          <div className="table-scroll">
            <table>
              <thead><tr><th>SKU</th><th>ON HAND</th><th>LAST UPDATED</th><th>ADD STOCK</th><th /></tr></thead>
              <tbody>
                {stockItems.map((item) => (
                  <tr key={item.sku}>
                    <td><span className="sku-chip">{item.sku}</span></td>
                    <td><span className={`stock-quantity ${item.quantity === 0 ? 'out-of-stock' : ''}`}>{item.quantity}<small> units</small></span></td>
                    <td className="muted-cell">{formatDate(item.updatedAt)}</td>
                    <td><input aria-label={`Quantity to add for ${item.sku}`} className="replenish-input" max="10000" min="1" onChange={(event) => setReplenishQuantities((current) => ({ ...current, [item.sku]: event.target.value }))} placeholder="Qty" type="number" value={replenishQuantities[item.sku] ?? ''} /></td>
                    <td><button className="button button-primary button-small" disabled={Boolean(replenishing[item.sku]) || Boolean(loading[item.sku])} onClick={() => replenish(item)} type="button">{replenishing[item.sku] ? <span className="spinner spinner-light" /> : 'Add stock'}</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
      <p className="footnote"><span className="notice-symbol notice-symbol-quiet">i</span> Replenishment only updates an existing SKU. Unknown SKUs return an API error.</p>
    </>
  );
}

function ReservationsScreen({ onReservation }) {
  const [orderId, setOrderId] = useState('');
  const [sku, setSku] = useState('');
  const [quantity, setQuantity] = useState('1');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState('');
  const [success, setSuccess] = useState('');
  const [refreshWarning, setRefreshWarning] = useState('');

  const validateId = () => {
    if (!uuidPattern.test(orderId.trim())) {
      setError('Enter a valid UUID for the order ID.');
      return false;
    }
    return true;
  };

  const lookup = async () => {
    setError('');
    setSuccess('');
    setResult(null);
    if (!validateId()) return;
    setLoading('get');
    try {
      setResult(await apiRequest(`/internal/reservations/${encodeURIComponent(orderId.trim())}`));
    } catch (requestError) {
      setError(getErrorText(requestError));
    } finally {
      setLoading('');
    }
  };

  const reserve = async (event) => {
    event.preventDefault();
    setError('');
    setSuccess('');
    if (!validateId()) return;
    const cleanSku = sku.trim();
    const count = Number(quantity);
    if (!skuPattern.test(cleanSku)) {
      setError('Use 1–50 uppercase letters, digits, or hyphens for the SKU.');
      return;
    }
    if (!Number.isInteger(count) || count < 1 || count > 20) {
      setError('Quantity must be a whole number from 1 to 20.');
      return;
    }
    setLoading('put');
    try {
      const reservation = await apiRequest(`/internal/reservations/${encodeURIComponent(orderId.trim())}`, {
        method: 'PUT',
        body: JSON.stringify({ sku: cleanSku, quantity: count }),
      });
      setResult(reservation);
      setSuccess('Reservation response received from the inventory service.');
      const refreshErrors = await onReservation(cleanSku);
      if (refreshErrors.length) setRefreshWarning(refreshErrors.join(' '));
    } catch (requestError) {
      setError(getErrorText(requestError));
    } finally {
      setLoading('');
    }
  };

  return (
    <>
      <PageHeading description="Direct service-level reservation lookup and reservation endpoint." eyebrow="INVENTORY CONTROL" title="Reservations" />
      <div className="notice notice-warning">
        <span className="notice-symbol">!</span>
        <div><strong>Advanced internal operation</strong><p>This endpoint bypasses the order workflow and can deduct stock without creating an order. Use an existing order ID and matching SKU/quantity when retrying; do not use this as a second step after order creation.</p></div>
      </div>
      <ErrorBanner>{error}</ErrorBanner>
      {success && <div className="notice notice-success"><span className="notice-symbol">✓</span><div><strong>Request completed</strong><p>{success}</p></div></div>}
      {refreshWarning && <div className="notice notice-warning"><span className="notice-symbol">!</span><div><strong>Reservation completed; some views may be stale</strong><p>{refreshWarning}</p></div></div>}
      <div className="form-layout reservation-layout">
        <section className="panel form-panel">
          <div className="panel-head"><div><h2>Reservation request</h2><p>Use an order UUID to look up or submit a reservation.</p></div><span className="step-number">API 06–07</span></div>
          <form className="stack-form" onSubmit={reserve} noValidate>
            <div className="field">
              <label htmlFor="reservation-id">Order ID <span className="required">*</span></label>
              <input id="reservation-id" autoComplete="off" onChange={(event) => { setOrderId(event.target.value); setResult(null); }} placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" value={orderId} />
              <span className="field-help">Valid UUID. Use the ID returned by order creation for safe retries.</span>
            </div>
            <div className="field">
              <label htmlFor="reservation-sku">SKU <span className="required">*</span></label>
              <input id="reservation-sku" autoComplete="off" maxLength={50} onChange={(event) => setSku(event.target.value)} placeholder="e.g. KB-100" value={sku} />
            </div>
            <div className="field quantity-field">
              <label htmlFor="reservation-quantity">Quantity <span className="required">*</span></label>
              <input id="reservation-quantity" max="20" min="1" onChange={(event) => setQuantity(event.target.value)} type="number" value={quantity} />
              <span className="field-help">Between 1 and 20 units.</span>
            </div>
            <div className="button-row">
              <button className="button button-light" disabled={Boolean(loading)} onClick={lookup} type="button">{loading === 'get' ? <><span className="spinner" /> Looking up…</> : 'Get reservation'}</button>
              <button className="button button-primary" disabled={Boolean(loading)} type="submit">{loading === 'put' ? <><span className="spinner spinner-light" /> Reserving…</> : 'Reserve stock'}</button>
            </div>
          </form>
        </section>
        <section className="panel result-panel">
          <div className="panel-head"><div><h2>API response</h2><p>Response from the inventory service.</p></div></div>
          {result ? (
            <div className="reservation-result">
              <div className="result-status"><span>RESERVATION STATUS</span><StatusBadge status={result.status} /></div>
              <dl className="detail-list">
                <div><dt>Order ID</dt><dd className="mono">{result.orderId}</dd></div>
                <div><dt>SKU</dt><dd><span className="sku-chip">{result.sku}</span></dd></div>
                <div><dt>Quantity</dt><dd>{result.quantity}</dd></div>
                <div><dt>Created</dt><dd>{formatDate(result.createdAt)}</dd></div>
              </dl>
              <details className="raw-response"><summary>View raw JSON response</summary><pre>{JSON.stringify(result, null, 2)}</pre></details>
            </div>
          ) : (
            <EmptyState icon="◷" title="No reservation selected" description="Look up a reservation or submit a request to see the service response." />
          )}
        </section>
      </div>
      <p className="footnote"><span className="notice-symbol notice-symbol-quiet">i</span> These internal routes are intentionally not exposed through the API gateway. Requests use the local Vite proxy to inventory-service.</p>
    </>
  );
}

function OrderDetailScreen({ customerId, onBack, orderId }) {
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    async function fetchOrder() {
      if (!customerId) {
        setError('Set a customer ID in the top bar to view this order.');
        setLoading(false);
        return;
      }
      setLoading(true);
      setError('');
      try {
        const result = await apiRequest(`/api/orders/${encodeURIComponent(orderId)}`, { customerId });
        if (active) setOrder(result);
      } catch (requestError) {
        if (active) setError(getErrorText(requestError));
      } finally {
        if (active) setLoading(false);
      }
    }
    fetchOrder();
    return () => { active = false; };
  }, [customerId, orderId]);

  return (
    <>
      <PageHeading action={<button className="button button-light" onClick={onBack} type="button">← Back to orders</button>} description="Order details loaded from the customer-scoped order API." eyebrow="ORDER MANAGEMENT" title="Order details" />
      {loading && <div className="loading-block"><span className="spinner spinner-large" /><span>Loading order…</span></div>}
      <ErrorBanner>{error}</ErrorBanner>
      {order && (
        <section className="panel detail-panel">
          <div className="detail-title"><div><div className="eyebrow">ORDER ID</div><h2 className="mono">{order.id}</h2></div><StatusBadge status={order.status} /></div>
          <dl className="detail-grid">
            <div><dt>SKU</dt><dd><span className="sku-chip">{order.sku}</span></dd></div>
            <div><dt>Quantity</dt><dd>{order.quantity} units</dd></div>
            <div><dt>Created at</dt><dd>{formatDate(order.createdAt)}</dd></div>
            <div><dt>Status</dt><dd><StatusBadge status={order.status} /></dd></div>
          </dl>
        </section>
      )}
    </>
  );
}

export default App;
