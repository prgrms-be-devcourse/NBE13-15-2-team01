import { requestApi } from './api.js';
import { button, element } from './dom.js';

// 내 예매(목록, 상세, 취소)와 모의 결제 화면
// GET   /api/v1/reservations/me?status=&page=   : 내 예매 목록 (최신순, 한 페이지 10개)
// GET   /api/v1/reservations/me/{id}            : 내 예매 상세
// PATCH /api/v1/reservations/me/{id}/cancel     : 내 예매 취소 (공연 시작 전까지)
// POST  /api/v1/reservations/{id}/payments      : 모의 결제 (결제 대기 예매를 확정)

const byId = (id) => document.getElementById(id);
const openReservations = byId('open-reservations');
const reservationsDialog = byId('reservations-dialog');
const statusFilters = byId('reservation-status-filters');
const reservationList = byId('reservation-list');
const reservationsStatus = byId('reservations-status');
const reservationPager = byId('reservation-pager');
const prevPage = byId('reservation-prev');
const nextPage = byId('reservation-next');
const pageInfo = byId('reservation-page');
const paymentDialog = byId('payment-dialog');
const paymentForm = byId('payment-form');
const paymentSummary = byId('payment-summary');
const submitPayment = byId('submit-payment');
const closePayment = byId('close-payment');
const paymentError = byId('payment-error');

const statusLabels = { PENDING: '결제 대기', CONFIRMED: '예매 확정', CANCELED: '취소됨' };
const numberFormat = new Intl.NumberFormat('ko-KR');
const dateTimeFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', weekday: 'short', hour: 'numeric', minute: '2-digit',
});

let currentStatus = '';
let currentPage = 0;
let listRequest;
// 결제할 예매와 결제 완료 후 실행할 함수
let paying = null;

// 서버의 LocalDateTime(시간대 없음)은 한국 시간이므로 +09:00을 붙여서 해석
function kstDate(value) {
  return value ? new Date(`${value}+09:00`) : null;
}

function formatTime(value) {
  const date = kstDate(value);
  return date && !Number.isNaN(date.getTime()) ? dateTimeFormat.format(date) : '-';
}

function seatNames(seats) {
  return seats.map((seat) => seat.seatName).join(', ');
}

function loginExpired(error) {
  return error.status === 401 ? '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.' : null;
}

// ===== 모의 결제 =====

// 결제 창 열기. reservation : reservationId, totalPrice, seats, expiresAt(선택)를 가진 객체
export function openPayment(reservation, onPaid) {
  paying = { reservationId: reservation.reservationId, onPaid };
  paymentForm.reset();
  paymentError.textContent = '';
  const deadline = reservation.expiresAt ? ` · 결제 마감 ${formatTime(reservation.expiresAt)}` : '';
  paymentSummary.textContent = `예매 #${reservation.reservationId} · ${seatNames(reservation.seats)} · `
    + `${numberFormat.format(reservation.totalPrice)}원${deadline}`;
  paymentDialog.showModal();
}

paymentDialog.addEventListener('cancel', (event) => {
  if (submitPayment.disabled) event.preventDefault();
});

paymentForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitPayment.disabled || !paying) return;
  const values = Object.fromEntries(new FormData(paymentForm));
  // 카드번호 사이의 공백이나 하이픈은 지우고 숫자만 보냄
  const cardNumber = values.cardNumber.replace(/[\s-]/g, '');
  const expiry = values.expiry.trim();
  const cvc = values.cvc.trim();
  // 서버와 같은 형식 검사 (잘못된 형식은 요청을 보내기 전에 화면에서 바로 안내)
  const formatError = !/^\d{16}$/.test(cardNumber) ? '카드번호는 숫자 16자리로 입력해 주세요.'
    : !/^(0[1-9]|1[0-2])\/\d{2}$/.test(expiry) ? '유효기간은 MM/YY 형식으로 입력해 주세요.'
      : !/^\d{3}$/.test(cvc) ? 'CVC는 숫자 3자리로 입력해 주세요.'
        : '';
  paymentError.textContent = formatError;
  if (formatError) return;
  submitPayment.disabled = closePayment.disabled = true;
  try {
    const payment = await requestApi(`reservations/${paying.reservationId}/payments`, {
      authenticated: true,
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cardNumber, expiry, cvc }),
    });
    const { onPaid } = paying;
    paying = null;
    paymentDialog.close();
    onPaid?.(payment);
  } catch (error) {
    paymentError.textContent = loginExpired(error) || error.message || '결제하지 못했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitPayment.disabled = closePayment.disabled = false;
  }
});

// ===== 내 예매 목록 =====

openReservations.addEventListener('click', () => {
  currentStatus = '';
  currentPage = 0;
  updateFilterButtons();
  reservationsDialog.showModal();
  void loadReservations();
});

reservationsDialog.addEventListener('close', () => listRequest?.abort());

// 상태 필터 : 전체 / 결제 대기 / 예매 확정 / 취소됨
statusFilters.addEventListener('click', (event) => {
  const filter = event.target.closest('[data-status]');
  if (!filter) return;
  currentStatus = filter.dataset.status;
  currentPage = 0;
  updateFilterButtons();
  void loadReservations();
});

function updateFilterButtons() {
  for (const filter of statusFilters.querySelectorAll('[data-status]')) {
    filter.setAttribute('aria-pressed', String(filter.dataset.status === currentStatus));
  }
}

prevPage.addEventListener('click', () => {
  if (currentPage > 0) {
    currentPage -= 1;
    void loadReservations();
  }
});

nextPage.addEventListener('click', () => {
  currentPage += 1;
  void loadReservations();
});

async function loadReservations() {
  listRequest?.abort();
  listRequest = new AbortController();
  const { signal } = listRequest;
  reservationsStatus.textContent = '예매 내역을 불러오는 중입니다.';
  reservationList.replaceChildren();
  reservationPager.hidden = true;
  try {
    const query = new URLSearchParams({ page: String(currentPage) });
    if (currentStatus) query.set('status', currentStatus);
    const page = await requestApi(`reservations/me?${query}`, { authenticated: true, signal });
    if (signal.aborted) return;
    renderReservations(page);
  } catch (error) {
    if (signal.aborted || error.name === 'AbortError') return;
    reservationsStatus.textContent = loginExpired(error) || error.message || '예매 내역을 불러오지 못했습니다.';
  }
}

function renderReservations(page) {
  reservationsStatus.textContent = page.content.length ? '' : '예매 내역이 없습니다.';
  reservationList.replaceChildren(...page.content.map(reservationItem));
  // 페이지가 2개 이상일 때만 이전/다음 버튼 표시
  reservationPager.hidden = page.totalPages <= 1;
  prevPage.disabled = page.page === 0;
  nextPage.disabled = !page.hasNext;
  pageInfo.textContent = `${page.page + 1} / ${Math.max(page.totalPages, 1)}`;
}

function reservationItem(reservation) {
  const item = element('li', 'reservation-item');
  const header = element('div', 'reservation-item-header');
  header.append(
    element('strong', 'reservation-title', reservation.performanceTitle),
    element('span', `reservation-badge status-${reservation.status.toLowerCase()}`, statusLabels[reservation.status]),
  );
  const meta = element('p', 'reservation-meta',
    `${formatTime(reservation.startAt)} · ${seatNames(reservation.seats)} · ${numberFormat.format(reservation.totalPrice)}원`);
  // 상세 영역 : 포스터 + 상세 정보 표 (상세 보기를 처음 누를 때 채움)
  const detail = element('div', 'reservation-detail-body');
  detail.hidden = true;
  const message = element('p', 'login-error');
  message.setAttribute('role', 'alert');

  const actions = element('div', 'delete-actions reservation-actions');
  const detailButton = button('button', '상세 보기', () => toggleDetail(reservation, detail, detailButton, message));
  actions.append(detailButton);

  if (reservation.status === 'PENDING') {
    actions.append(button('button button-primary', '결제하기', () => openPayment(reservation, () => loadReservations())));
  }
  // 취소는 공연 시작 전, 취소되지 않은 예매만 가능
  const notStarted = kstDate(reservation.startAt) > new Date();
  if (reservation.status !== 'CANCELED' && notStarted) {
    actions.append(cancelControls(reservation, actions, message));
  }

  item.append(header, meta, detail, actions, message);
  return item;
}

// 상세 보기 : 처음 열 때만 서버에서 상세를 가져옴
async function toggleDetail(reservation, detail, detailButton, message) {
  if (!detail.hidden) {
    detail.hidden = true;
    detailButton.textContent = '상세 보기';
    return;
  }
  message.textContent = '';
  if (!detail.childElementCount) {
    detailButton.disabled = true;
    try {
      const data = await requestApi(`reservations/me/${reservation.reservationId}`, { authenticated: true });
      const rows = [
        ['예매 번호', `#${data.reservationId}`],
        ['공연장', data.venueName || '-'],
        ['공연 일시', formatTime(data.startAt)],
        ['좌석', data.seats.map((seat) => `${seat.seatName}(${seat.grade} ${numberFormat.format(seat.price)}원)`).join(', ')],
        ['총액', `${numberFormat.format(data.totalPrice)}원`],
        ['예매 일시', formatTime(data.reservedAt)],
      ];
      if (data.status === 'PENDING') rows.push(['결제 마감', formatTime(data.expiresAt)]);
      if (data.canceledAt) rows.push(['취소 일시', formatTime(data.canceledAt)]);
      const table = element('dl', 'reservation-detail');
      table.append(...rows.flatMap(([term, value]) => [element('dt', '', term), element('dd', '', value)]));
      detail.replaceChildren(reservationPoster(data.posterUrl), table);
    } catch (error) {
      message.textContent = loginExpired(error) || error.message || '상세 정보를 불러오지 못했습니다.';
      return;
    } finally {
      detailButton.disabled = false;
    }
  }
  detail.hidden = false;
  detailButton.textContent = '상세 닫기';
}

// 상세 응답의 posterUrl로 포스터 표시
// 포스터가 없거나, http(s) 주소가 아니거나, 이미지를 불러오지 못하면 기본 공연장 이미지로 대신 표시
function reservationPoster(posterUrl) {
  const fallback = 'images/theater.jpg';
  const frame = element('span', 'reservation-poster');
  const img = element('img');
  img.alt = '';
  img.decoding = 'async';
  img.src = fallback;
  if (posterUrl) {
    try {
      const url = new URL(posterUrl, location.href);
      if (url.protocol === 'https:' || url.protocol === 'http:') {
        img.dataset.cover = 'poster';
        img.addEventListener('error', () => {
          delete img.dataset.cover;
          img.src = fallback;
        }, { once: true });
        img.src = url.href;
      }
    } catch {
      // 주소 형식이 잘못되면 기본 이미지 유지
    }
  }
  frame.append(img);
  return frame;
}

// 예매 취소 : 되돌릴 수 없으므로 한 번 더 확인한 뒤 취소
function cancelControls(reservation, actions, message) {
  const wrapper = element('span', 'reservation-cancel');
  const confirmBox = element('span', 'reservation-cancel-confirm');
  confirmBox.hidden = true;

  const openConfirm = button('button danger-button', '예매 취소', () => {
    openConfirm.hidden = true;
    confirmBox.hidden = false;
    message.textContent = '';
  });
  const keep = button('button', '취소 안 함', () => {
    confirmBox.hidden = true;
    openConfirm.hidden = false;
  });
  const submit = button('button danger-submit', '정말 취소하기', async () => {
    submit.disabled = keep.disabled = true;
    actions.inert = true;
    try {
      await requestApi(`reservations/me/${reservation.reservationId}/cancel`, { authenticated: true, method: 'PATCH' });
      await loadReservations();
    } catch (error) {
      message.textContent = loginExpired(error) || error.message || '예매를 취소하지 못했습니다.';
      submit.disabled = keep.disabled = false;
      actions.inert = false;
    }
  });
  confirmBox.append(element('span', 'reservation-cancel-text', '좌석이 다시 풀립니다.'), keep, submit);
  wrapper.append(openConfirm, confirmBox);
  return wrapper;
}
