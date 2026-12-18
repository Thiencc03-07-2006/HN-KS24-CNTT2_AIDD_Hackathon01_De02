import { useEffect, useRef, useState } from "react";
import {
  createRental,
  extendRental,
  fetchDevices,
  fetchHealth,
  fetchRentalDetail,
  fetchRentals,
  fetchReturnReport,
  pickUpRental,
  returnRental,
} from "./api/rentalsApi";

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  PICKED_UP: "Đang thuê",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const CATEGORY_LABELS = {
  CAMERA: "Máy ảnh",
  LENS: "Ống kính",
};

const EMPTY_FILTERS = { status: "", category: "", date: "" };

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function addDays(isoDate, deltaDays) {
  if (!isoDate || !/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) return "";
  const [year, month, day] = isoDate.split("-").map(Number);
  const dt = new Date(Date.UTC(year, month - 1, day + deltaDays));
  return dt.toISOString().slice(0, 10);
}

function firstDayOfMonth(isoDate) {
  if (!isoDate || !/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) return "";
  return `${isoDate.slice(0, 7)}-01`;
}

export default function App() {
  const [today, setToday] = useState("...");
  const [devices, setDevices] = useState([]);
  const [rentals, setRentals] = useState([]);
  const [form, setForm] = useState({
    deviceId: "",
    customerName: "",
    startDate: "",
    endDate: "",
  });
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [banner, setBanner] = useState(null);
  const [loadingList, setLoadingList] = useState(false);
  const [busyAction, setBusyAction] = useState(false);

  // Active panel: { mode: "extend" | "history" | "return", rentalId: number } | null
  const [activePanel, setActivePanel] = useState(null);
  const [detailRental, setDetailRental] = useState(null);
  const [extensionHistory, setExtensionHistory] = useState([]);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [extendDate, setExtendDate] = useState("");
  const [lastExtensionFee, setLastExtensionFee] = useState(null);
  const [damageFeeInput, setDamageFeeInput] = useState("");
  const [lastSettlement, setLastSettlement] = useState(null);

  const [reportRange, setReportRange] = useState({ from: "", to: "" });
  const [reportData, setReportData] = useState(null);
  const [reportError, setReportError] = useState("");
  const [loadingReport, setLoadingReport] = useState(false);

  const listRequestIdRef = useRef(0);
  const detailRequestIdRef = useRef(0);
  const activePanelRef = useRef(null);
  activePanelRef.current = activePanel;

  function buildDefaultForm(deviceList, systemToday) {
    return {
      deviceId: deviceList.length > 0 ? String(deviceList[0].id) : "",
      customerName: "",
      startDate: systemToday && systemToday !== "..." ? systemToday : "",
      endDate: systemToday && systemToday !== "..." ? addDays(systemToday, 1) : "",
    };
  }

  async function refreshList(nextFilters = filters) {
    const reqId = ++listRequestIdRef.current;
    setLoadingList(true);
    try {
      const [healthData, rentalsData] = await Promise.all([
        fetchHealth(),
        fetchRentals(nextFilters),
      ]);
      if (reqId !== listRequestIdRef.current) return;
      setToday(healthData.today);
      setRentals(rentalsData.rentals);
      setForm((prev) => ({
        ...prev,
        startDate: prev.startDate || healthData.today,
        endDate: prev.endDate || addDays(healthData.today, 1),
      }));
      setReportRange((prev) => ({
        from: prev.from || firstDayOfMonth(healthData.today),
        to: prev.to || healthData.today,
      }));
    } catch (err) {
      if (reqId !== listRequestIdRef.current) return;
      setBanner({ type: "err", text: err.message });
    } finally {
      if (reqId === listRequestIdRef.current) {
        setLoadingList(false);
      }
    }
  }

  useEffect(() => {
    refreshList(EMPTY_FILTERS);
    fetchDevices()
      .then((data) => {
        setDevices(data.devices);
        setForm((prev) => ({
          ...prev,
          deviceId: prev.deviceId || (data.devices.length > 0 ? String(data.devices[0].id) : ""),
        }));
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function loadDetail(rentalId) {
    const reqId = ++detailRequestIdRef.current;
    setLoadingDetail(true);
    try {
      const data = await fetchRentalDetail(rentalId);
      if (reqId !== detailRequestIdRef.current || activePanelRef.current?.rentalId !== rentalId) {
        return null;
      }
      setDetailRental(data.rental);
      setExtensionHistory(data.history || []);
      return data;
    } catch (err) {
      if (reqId !== detailRequestIdRef.current || activePanelRef.current?.rentalId !== rentalId) {
        return null;
      }
      setBanner({ type: "err", text: err.message });
      return null;
    } finally {
      if (reqId === detailRequestIdRef.current) {
        setLoadingDetail(false);
      }
    }
  }

  async function handleCreate(event) {
    event.preventDefault();
    setBusyAction(true);
    try {
      const data = await createRental({
        ...form,
        deviceId: form.deviceId === "" ? null : Number(form.deviceId),
      });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.rental.id}` });
      setForm(buildDefaultForm(devices, today));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusyAction(false);
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function clearFilters() {
    setFilters(EMPTY_FILTERS);
    refreshList(EMPTY_FILTERS);
  }

  async function handlePickUp(rental) {
    setBusyAction(true);
    try {
      const data = await pickUpRental(rental.id);
      setBanner({
        type: "ok",
        text: `Đã nhận máy cho đơn #${data.rental.id} (${STATUS_LABELS[data.rental.status]})`,
      });
      await refreshList();
      if (activePanel?.rentalId === rental.id) {
        await loadDetail(rental.id);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusyAction(false);
    }
  }

  async function openPanel(mode, rental) {
    const nextPanel = { mode, rentalId: rental.id };
    activePanelRef.current = nextPanel;
    setActivePanel(nextPanel);
    setDetailRental(rental);
    setExtensionHistory([]);
    setLastExtensionFee(null);
    setLastSettlement(null);
    if (mode === "extend") {
      setExtendDate(addDays(rental.endDate, 1));
    }
    if (mode === "return") {
      setDamageFeeInput("");
    }
    await loadDetail(rental.id);
  }

  function closePanel() {
    detailRequestIdRef.current += 1;
    activePanelRef.current = null;
    setActivePanel(null);
    setDetailRental(null);
    setExtensionHistory([]);
    setLastExtensionFee(null);
    setLastSettlement(null);
  }

  async function handleExtendSubmit(event) {
    event.preventDefault();
    if (!activePanel) return;
    const targetRentalId = activePanel.rentalId;
    setBusyAction(true);
    try {
      const data = await extendRental(targetRentalId, extendDate);
      if (activePanelRef.current?.rentalId === targetRentalId) {
        setDetailRental(data.rental);
        setExtensionHistory(data.history || []);
        setLastExtensionFee(data.fee);
        setExtendDate(addDays(data.rental.endDate, 1));
      }
      setBanner({
        type: "ok",
        text: `Đã gia hạn đơn #${data.rental.id} đến ${data.rental.endDate} · Phí lần này: ${money(data.fee)}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusyAction(false);
    }
  }

  async function handleReturnSubmit(event) {
    event.preventDefault();
    if (!activePanel) return;
    const targetRentalId = activePanel.rentalId;
    setBusyAction(true);
    try {
      const data = await returnRental(targetRentalId, damageFeeInput);
      const returned = data.rental;
      if (activePanelRef.current?.rentalId === targetRentalId) {
        setDetailRental(returned);
        setLastSettlement(returned);
      }
      setBanner({
        type: "ok",
        text: `Đã trả máy đơn #${returned.id} · Hoàn cọc: ${money(returned.refundAmount)} · Thu thêm: ${money(returned.extraCharge)}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusyAction(false);
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    setLoadingReport(true);
    setReportError("");
    try {
      const data = await fetchReturnReport(reportRange.from, reportRange.to);
      setReportData(data);
    } catch (err) {
      setReportData(null);
      setReportError(err.message);
    } finally {
      setLoadingReport(false);
    }
  }

  return (
    <div>
      <h1>LensHub</h1>
      <div className="meta">Quản lý thuê thiết bị chụp ảnh · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`} role="status">{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn thuê</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select
            aria-label="Thiết bị"
            value={form.deviceId}
            onChange={(e) => setForm({ ...form, deviceId: e.target.value })}
          >
            {devices.length === 0 && <option value="">Chưa có thiết bị</option>}
            {devices.map((device) => (
              <option key={device.id} value={device.id}>
                {device.name} [{device.category}] ({money(device.dailyRate)}/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={form.startDate}
              onChange={(e) => setForm({ ...form, startDate: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={form.endDate}
              onChange={(e) => setForm({ ...form, endDate: e.target.value })}
            />
          </label>
          <button type="submit" disabled={busyAction || devices.length === 0}>
            Tạo đơn
          </button>
        </form>
      </div>

      <div className="card">
        <h3>Báo cáo trả máy</h3>
        <form className="filter-row" onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              aria-label="Báo cáo từ ngày"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              aria-label="Báo cáo đến ngày"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit" disabled={loadingReport}>
            {loadingReport ? "Đang tải..." : "Xem báo cáo"}
          </button>
        </form>
        {reportError && <div className="banner err">{reportError}</div>}
        {reportData && (
          <div className="report-grid">
            <div className="stat-box">
              <div className="stat-label">Số đơn đã trả</div>
              <div className="stat-value">{reportData.returnedCount}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Số đơn trả trễ</div>
              <div className="stat-value">{reportData.lateCount}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Tỷ lệ trả trễ</div>
              <div className="stat-value">{reportData.lateRate}%</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Doanh thu</div>
              <div className="stat-value">{money(reportData.revenue)}</div>
            </div>
          </div>
        )}
      </div>

      {activePanel && detailRental && (
        <div className="card panel-highlight">
          <div className="panel-header">
            <h3>
              {activePanel.mode === "extend" && `Gia hạn đơn #${detailRental.id}`}
              {activePanel.mode === "history" && `Lịch sử gia hạn đơn #${detailRental.id}`}
              {activePanel.mode === "return" && `Trả máy & quyết toán đơn #${detailRental.id}`}
            </h3>
            <button type="button" className="secondary" disabled={busyAction} onClick={closePanel}>
              Đóng
            </button>
          </div>
          <div className="subtext">
            {detailRental.device?.name} [{detailRental.device?.category}] · Khách: {detailRental.customerName} ·{" "}
            {detailRental.startDate} → {detailRental.endDate} · Cọc: {money(detailRental.deposit)} ·{" "}
            Đã gia hạn: {detailRental.extensionCount} lần ({money(detailRental.extensionFee)})
          </div>

          {activePanel.mode === "extend" && (
            <form className="inline-form" onSubmit={handleExtendSubmit}>
              <label>
                Ngày trả mới{" "}
                <input
                  type="date"
                  aria-label="Ngày trả mới"
                  value={extendDate}
                  onChange={(e) => setExtendDate(e.target.value)}
                />
              </label>
              <button type="submit" disabled={busyAction}>
                Xác nhận gia hạn
              </button>
            </form>
          )}

          {lastExtensionFee !== null && (
            <div className="banner ok">
              Phí gia hạn vừa thực hiện: {money(lastExtensionFee)}
            </div>
          )}

          {activePanel.mode === "return" && detailRental.status === "PICKED_UP" && (
            <form className="inline-form" onSubmit={handleReturnSubmit}>
              <label>
                Phí hư hỏng (VND, không bắt buộc){" "}
                <input
                  type="text"
                  inputMode="numeric"
                  aria-label="Phí hư hỏng"
                  placeholder="0"
                  value={damageFeeInput}
                  onChange={(e) => setDamageFeeInput(e.target.value)}
                />
              </label>
              <button type="submit" disabled={busyAction}>
                Xác nhận trả máy
              </button>
            </form>
          )}

          {(lastSettlement || detailRental.status === "RETURNED") && (
            <div className="settlement-box">
              <strong>Quyết toán đơn #{detailRental.id}</strong> · Ngày trả: {detailRental.returnedDate}
              <div className="settlement-grid">
                <span>Tiền thuê: {money(detailRental.rentalFee)}</span>
                <span>Phí gia hạn: {money(detailRental.extensionFee)}</span>
                <span>Phí trễ: {money(detailRental.lateFee)}</span>
                <span>Phí hư hỏng: {money(detailRental.damageFee)}</span>
                <span>Hoàn cọc: {money(detailRental.refundAmount)}</span>
                <span>Thu thêm: {money(detailRental.extraCharge)}</span>
              </div>
            </div>
          )}

          <div className="history-section">
            <h4>Lịch sử gia hạn (MySQL)</h4>
            {loadingDetail ? (
              <div className="subtext">Đang tải lịch sử...</div>
            ) : extensionHistory.length === 0 ? (
              <div className="subtext">
                {detailRental.extensionCount > 0
                  ? `Đơn ghi nhận ${detailRental.extensionCount} lần gia hạn từ dữ liệu ban đầu, chưa có bản ghi chi tiết trong rental_extensions.`
                  : "Chưa có lịch sử gia hạn được ghi nhận."}
              </div>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Ngày kết thúc cũ</th>
                    <th>Ngày kết thúc mới</th>
                    <th>Số ngày thêm</th>
                    <th>Phí gia hạn</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {extensionHistory.map((item) => (
                    <tr key={item.id}>
                      <td>{item.id}</td>
                      <td>{item.oldEndDate}</td>
                      <td>{item.newEndDate}</td>
                      <td>{item.addedDays}</td>
                      <td>{money(item.fee)}</td>
                      <td>{item.extendedDate}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </div>
      )}

      <div className="card">
        <h3>Danh sách đơn thuê</h3>
        <div className="filter-row">
          <select
            aria-label="Lọc trạng thái"
            value={filters.status}
            onChange={(e) => changeFilter("status", e.target.value)}
          >
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
          <select
            aria-label="Lọc loại thiết bị"
            value={filters.category}
            onChange={(e) => changeFilter("category", e.target.value)}
          >
            <option value="">Tất cả loại thiết bị</option>
            {Object.entries(CATEGORY_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label} ({value})
              </option>
            ))}
          </select>
          <label>
            Đang thuê vào ngày{" "}
            <input
              type="date"
              aria-label="Đang thuê vào ngày"
              value={filters.date}
              onChange={(e) => changeFilter("date", e.target.value)}
            />
          </label>
          <button type="button" className="secondary" onClick={clearFilters}>
            Xoá bộ lọc
          </button>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Thiết bị</th>
                <th>Khách</th>
                <th>Thời gian</th>
                <th>Tiền thuê</th>
                <th>Cọc</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {loadingList ? (
                <tr>
                  <td colSpan={8} className="empty-cell">
                    Đang tải danh sách...
                  </td>
                </tr>
              ) : rentals.length === 0 ? (
                <tr>
                  <td colSpan={8} className="empty-cell">
                    Không có đơn thuê nào khớp bộ lọc.
                  </td>
                </tr>
              ) : (
                rentals.map((rental) => (
                  <tr key={rental.id}>
                    <td>{rental.id}</td>
                    <td>
                      <div>{rental.device?.name}</div>
                      <span className="badge">{rental.device?.category}</span>
                    </td>
                    <td>{rental.customerName}</td>
                    <td>
                      <div>
                        {rental.startDate} → {rental.endDate}
                      </div>
                      {rental.returnedDate && (
                        <div className="cell-note">Trả: {rental.returnedDate}</div>
                      )}
                    </td>
                    <td>
                      <div>{money(rental.rentalFee + rental.extensionFee)}</div>
                      {rental.extensionCount > 0 && (
                        <div className="cell-note">
                          Gia hạn: {rental.extensionCount} lần
                        </div>
                      )}
                    </td>
                    <td>{money(rental.deposit)}</td>
                    <td>
                      <span className={`status-pill status-${rental.status}`}>
                        {STATUS_LABELS[rental.status] || rental.status}
                      </span>
                      {rental.status === "RETURNED" && (
                        <div className="cell-note">
                          Trễ: {money(rental.lateFee)} · Hư: {money(rental.damageFee)}
                          <br />
                          Hoàn: {money(rental.refundAmount)} · Thu thêm: {money(rental.extraCharge)}
                        </div>
                      )}
                    </td>
                    <td>
                      <div className="actions-cell">
                        {rental.status === "RESERVED" && (
                          <button
                            type="button"
                            disabled={busyAction}
                            onClick={() => handlePickUp(rental)}
                          >
                            Nhận máy
                          </button>
                        )}
                        {(rental.status === "RESERVED" || rental.status === "PICKED_UP") && (
                          <button
                            type="button"
                            className="secondary"
                            disabled={busyAction}
                            onClick={() => openPanel("extend", rental)}
                          >
                            Gia hạn
                          </button>
                        )}
                        {rental.status === "PICKED_UP" && (
                          <button
                            type="button"
                            className="warn"
                            disabled={busyAction}
                            onClick={() => openPanel("return", rental)}
                          >
                            Trả máy
                          </button>
                        )}
                        <button
                          type="button"
                          className="ghost"
                          disabled={busyAction}
                          onClick={() => openPanel("history", rental)}
                        >
                          Lịch sử
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
