import { accessToken, requestApi } from './api.js';
import { isAdmin, isLoggedIn, openLoginDialog, showPerformanceForm } from './auth.js';
import { openPayment } from './reservations.js';
import { button, element } from './dom.js';

const preview = new URLSearchParams(location.search).get('preview') === '1';
const byId = (id) => document.getElementById(id);
const search = byId('search');
const filters = byId('filters');
const count = byId('results-count');
const catalogStatus = byId('catalog-status');
const cards = byId('cards');
const dialog = byId('detail');
const detailSummary = byId('detail-summary');
const scheduleSection = byId('schedule-section');
const schedules = byId('schedules');
const seatSection = byId('seat-section');
const seats = byId('seats');
const reservationFeedback = byId('reservation-feedback');
const closeDetail = byId('close-detail');
const adminActions = byId('performance-admin');
const openDelete = byId('open-delete-performance');
const deleteForm = byId('delete-performance-form');
const deletePrompt = byId('delete-performance-confirmation');
const deleteError = byId('delete-performance-error');
const cancelDelete = byId('cancel-delete-performance');
const submitDelete = byId('submit-delete-performance');
const openScheduleForm = byId('open-schedule-form');
const scheduleForm = byId('schedule-form');
const scheduleDate = byId('schedule-start-at');
const seatLayoutFields = byId('schedule-seat-layout');
const scheduleSeatRows = byId('schedule-seat-rows');
const scheduleSeatsPerRow = byId('schedule-seats-per-row');
const scheduleSeatGrade = byId('schedule-seat-grade');
const scheduleSeatPrice = byId('schedule-seat-price');
const scheduleSeatPreview = byId('schedule-seat-preview');
const scheduleSeatPreviewSummary = byId('schedule-seat-preview-summary');
const scheduleError = byId('schedule-form-error');
const scheduleFeedback = byId('schedule-feedback');
const cancelSchedule = byId('cancel-schedule-form');
const submitSchedule = byId('submit-schedule');
let editingSchedule;
let deletingSchedule;
let deleteTrigger;

const covers = new Map([
  ['뮤지컬', 'images/musical.jpg'],
  ['연극', 'images/play.jpg'],
  ['콘서트', 'images/concert.jpg'],
]);
const numberFormat = new Intl.NumberFormat('ko-KR');
const dayFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', weekday: 'short',
});
const timeFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', hour: 'numeric', minute: '2-digit',
});

let performances = [];
let activeGenre;
let detailRequest;
let seatRequest;
let catalogRequest;
let scheduleRequest;
let activePerformance;

function showStatus(container, message, actions = []) {
  const box = element('div', 'status-box');
  const text = element('p', '', message);
  text.setAttribute('role', 'status');
  box.append(text);
  if (actions.length) {
    const controls = element('div', 'status-actions');
    controls.append(...actions);
    box.append(controls);
  }
  container.replaceChildren(box);
}

async function getData(path, signal) {
  if (preview) {
    const { getPreviewData } = await import('./preview.js');
    signal?.throwIfAborted();
    return getPreviewData(path);
  }
  return requestApi(path, { signal });
}

function genreOf(performance) {
  return performance.genre?.trim() || '기타';
}

function dateRange({ startDate, endDate }) {
  const format = (date) => date?.replaceAll('-', '.');
  if (startDate && endDate && startDate !== endDate) {
    return `${format(startDate)} – ${format(endDate)}`;
  }
  return format(startDate || endDate) || '공연 기간 미정';
}

function scheduleTime(value) {
  const date = new Date(`${value}+09:00`);
  if (Number.isNaN(date.getTime())) return '시간 미정';
  return `${dayFormat.format(date)} · ${timeFormat.format(date)}`;
}

function posterFor(performance, lazy = false) {
  const frame = element('span', 'poster');
  const img = element('img');
  const fallback = covers.get(genreOf(performance)) ?? 'images/theater.jpg';
  img.alt = '';
  img.decoding = 'async';
  if (lazy) img.loading = 'lazy';
  img.src = fallback;

  if (performance.posterUrl) {
    try {
      const url = new URL(performance.posterUrl, location.href);
      if (url.protocol === 'https:' || url.protocol === 'http:') {
        img.dataset.cover = 'poster';
        img.addEventListener('error', () => {
          delete img.dataset.cover;
          img.src = fallback;
        }, { once: true });
        img.src = url.href;
      }
    } catch {
      // Keep the genre cover if the stored poster URL is invalid.
    }
  }
  frame.append(img);
  return frame;
}

const bookingOpenMonths = 1;
const tabBookable = byId('tab-bookable');
const tabAll = byId('tab-all');
const viewHelp = byId('view-help');
const catalogHeading = byId('catalog-heading');
let view = 'bookable';
const tabWished = byId('tab-wished');
const wished = new Set();
let searchResults = null;
let searchTimer;
let searchRequest;
let wishRequest;

function pad(value) {
  return String(value).padStart(2, '0');
}

function seoulToday() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());
}

function monthsEarlier(dateString, months) {
  const [year, month, day] = dateString.split('-').map(Number);
  const total = year * 12 + (month - 1) - months;
  const targetYear = Math.floor(total / 12);
  const targetMonth = total % 12;
  const lastDay = new Date(Date.UTC(targetYear, targetMonth + 1, 0)).getUTCDate();
  return `${targetYear}-${pad(targetMonth + 1)}-${pad(Math.min(day, lastDay))}`;
}

// 공연 카드의 예매 기간
// 서버는 회차마다 '회차 시작일 1개월 전 00:00 ~ 회차 시작 전'에 예매를 받음 (ReservationPolicy)
// 공연 목록에는 회차 정보가 없으므로 첫 회차(공연 시작일)가 열리는 날부터 마지막 회차(공연 종료일)까지로 표시
function bookingWindow({ startDate, endDate }) {
  if (!startDate) return null;
  return { opens: monthsEarlier(startDate, bookingOpenMonths), closes: endDate || startDate };
}

// 회차별 예매 가능 여부 : 서버(ReservationPolicy)와 같은 기준
// - OPEN이 아니면 마감
// - 회차 시작 시각부터는 예매 불가
// - 회차 시작일 1개월 전 00:00(한국 시간)부터 예매 가능
function scheduleBooking(schedule, now = new Date()) {
  const startAt = new Date(`${schedule.startAt}+09:00`);
  const opensAt = new Date(`${monthsEarlier(schedule.startAt.slice(0, 10), bookingOpenMonths)}T00:00:00+09:00`);
  if (schedule.status !== 'OPEN') {
    return { open: false, label: '마감', message: '마감된 회차입니다.' };
  }
  if (now >= startAt) {
    return { open: false, label: '예매 종료', message: '이미 시작한 회차라 예매할 수 없습니다.' };
  }
  if (now < opensAt) {
    const opensDay = dayFormat.format(opensAt);
    return { open: false, label: `${opensDay} 오픈`, message: `${opensDay} 00:00부터 예매할 수 있습니다.` };
  }
  return { open: true, label: '예매 가능', message: '' };
}

function isBookable(performance, today) {
  const period = bookingWindow(performance);
  return Boolean(period) && today >= period.opens && today <= period.closes;
}

function formatDay(date) {
  return date.replaceAll('-', '.');
}

function bookingInfo(performance, today) {
  const period = bookingWindow(performance);
  if (!period) return { text: '예매 일정 미정', open: false };
  if (today < period.opens) return { text: `예매 오픈 ${formatDay(period.opens)}`, open: false };
  if (today > period.closes) return { text: '예매 마감', open: false };
  return { text: `예매 ${formatDay(period.opens)} – ${formatDay(period.closes)}`, open: true };
}

function viewList(list, today) {
  if (view === 'all') return list;
  if (view === 'wished') return list.filter((performance) => wished.has(performance.id));
  return list
    .filter((performance) => isBookable(performance, today))
    .sort((a, b) => a.startDate.localeCompare(b.startDate));
}

function visiblePerformances(today) {
  return viewList(searchResults ?? performances, today);
}

function syncWishButton(control) {
  const on = wished.has(Number(control.dataset.id));
  control.setAttribute('aria-pressed', String(on));
  control.textContent = on ? '♥' : '♡';
  control.setAttribute('aria-label', `${control.dataset.title} ${on ? '찜 해제' : '찜하기'}`);
}

async function toggleWish(performance, control) {
  if (!isLoggedIn()) {
    byId('open-login').click();
    return;
  }
  const { id } = performance;
  const next = !wished.has(id);
  if (next) wished.add(id); else wished.delete(id);
  control.disabled = true;
  byId('catalog-feedback').textContent = '';
  if (view === 'wished' && !next) renderCards(); else syncWishButton(control);
  try {
    await requestApi(`wishes/${id}`, { method: next ? 'PUT' : 'DELETE', authenticated: true });
  } catch (error) {
    if (next) wished.delete(id); else wished.add(id);
    byId('catalog-feedback').textContent = error.status === 401
      ? '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.'
      : error.message || '찜 상태를 바꾸지 못했습니다. 잠시 후 다시 시도해 주세요.';
    renderCards();
  } finally {
    control.disabled = false;
  }
}

async function loadWishes() {
  wishRequest?.abort();
  wishRequest = new AbortController();
  const { signal } = wishRequest;
  wished.clear();
  const canWish = !preview && isLoggedIn();
  tabWished.hidden = !canWish;
  if (!canWish) {
    if (view === 'wished') setView('bookable'); else { renderFilters(); renderCards(); }
    return;
  }
  try {
    const list = await requestApi('wishes', { authenticated: true, signal });
    if (signal.aborted) return;
    for (const performance of list) wished.add(performance.id);
  } catch {
    if (signal.aborted) return;
  }
  renderFilters();
  renderCards();
}

function makeCard(performance, booking) {
  const card = button('card', undefined, () => openPerformance(performance));
  card.setAttribute('aria-label', `${performance.title} 상세 보기`);
  const info = element('span', 'card-info');
  const link = element('span', 'card-link', '회차·좌석 보기');
  link.append(element('span', '', '↗'));
  info.append(
    element('span', 'genre', genreOf(performance)),
    element('span', 'card-title', performance.title),
    element('span', 'card-meta', performance.venueName || '공연장 미정'),
    element('span', 'card-meta', dateRange(performance)),
  );
  if (booking) {
    info.append(element('span', booking.open ? 'card-meta card-booking' : 'card-meta card-booking-muted', booking.text));
  }
  info.append(link);
  card.append(posterFor(performance, true), info);
  const wrap = element('div', 'card-wrap');
  const wish = button('wish-button', '', () => toggleWish(performance, wish));
  wish.dataset.id = String(performance.id);
  wish.dataset.title = performance.title;
  syncWishButton(wish);
  wrap.append(card, wish);
  return wrap;
}

function applyGenre(genre) {
  activeGenre = genre;
  for (const filter of filters.children) {
    filter.setAttribute('aria-pressed', String((filter.dataset.genre ?? undefined) === genre));
  }
  renderCards();
}

function renderFilters() {
  const genres = new Set(viewList(performances, seoulToday()).map(genreOf));
  if (!genres.has(activeGenre)) activeGenre = undefined;
  const allButton = button('filter', '전체', () => applyGenre(undefined));
  allButton.setAttribute('aria-pressed', String(activeGenre === undefined));
  filters.replaceChildren(allButton);
  for (const genre of genres) {
    const filter = button('filter', genre, () => applyGenre(genre));
    filter.dataset.genre = genre;
    filter.setAttribute('aria-pressed', String(genre === activeGenre));
    filters.append(filter);
  }
}

function previewLink() {
  const link = element('a', 'button', '샘플 화면 보기');
  link.href = '?preview=1#performances';
  return link;
}

function renderCards() {
  const today = seoulToday();
  const source = visiblePerformances(today);
  const query = search.value.trim().toLocaleLowerCase('ko-KR');
  const clientQuery = searchResults === null ? query : '';
  const matches = source.filter((performance) => {
    const matchesGenre = !activeGenre || genreOf(performance) === activeGenre;
    const matchesQuery = !clientQuery || [performance.title, performance.venueName]
      .some((value) => value?.toLocaleLowerCase('ko-KR').includes(clientQuery));
    return matchesGenre && matchesQuery;
  });
  const label = { all: '공연', wished: '찜한 공연', bookable: '예매 가능' }[view];
  count.textContent = `${label} ${numberFormat.format(matches.length)}개`;
  cards.replaceChildren(...matches.map((performance) => makeCard(performance, bookingInfo(performance, today))));
  catalogStatus.replaceChildren();
  if (!performances.length) {
    showStatus(catalogStatus, '등록된 공연이 없습니다.', [previewLink()]);
  } else if (view === 'wished' && !wished.size) {
    showStatus(catalogStatus, '찜한 공연이 없습니다. 공연 카드의 하트를 눌러 담아 보세요.', [
      button('button', '전체공연 보기', () => setView('all')),
    ]);
  } else if (view === 'bookable' && !viewList(performances, today).length) {
    showStatus(catalogStatus, '지금 예매할 수 있는 공연이 없습니다.', [
      button('button', '전체공연 보기', () => setView('all')),
    ]);
  } else if (!matches.length) {
    showStatus(catalogStatus, '검색 조건에 맞는 공연이 없습니다.', [
      button('button', '검색 초기화', () => {
        search.value = '';
        search.focus();
        searchResults = null;
        applyGenre(undefined);
      }),
    ]);
  }
}

function setView(next) {
  view = next;
  tabBookable.setAttribute('aria-pressed', String(view === 'bookable'));
  tabAll.setAttribute('aria-pressed', String(view === 'all'));
  tabWished.setAttribute('aria-pressed', String(view === 'wished'));
  catalogHeading.textContent = { all: '전체공연', wished: '찜한 공연', bookable: '예매 가능한 공연' }[view];
  viewHelp.textContent = {
    all: '등록된 모든 공연입니다. 예매 기간이 아닌 공연은 상세만 볼 수 있습니다.',
    wished: '하트를 눌러 담아 둔 공연입니다.',
    bookable: '회차 시작 1개월 전 00:00부터 회차 시작 전까지 예매할 수 있습니다.',
  }[view];
  activeGenre = undefined;
  renderFilters();
  renderCards();
}

async function loadCatalog() {
  catalogRequest?.abort();
  catalogRequest = new AbortController();
  const { signal } = catalogRequest;
  showStatus(catalogStatus, '공연을 불러오는 중입니다.');
  try {
    const list = await getData('performances', signal);
    if (signal.aborted) return;
    performances = list;
    searchResults = null;
    search.disabled = !performances.length;
    renderFilters();
    renderCards();
    if (search.value.trim()) void runSearch();
  } catch (error) {
    if (signal.aborted) return;
    showStatus(catalogStatus, error.message || '공연 목록을 불러올 수 없습니다.', [
      button('button', '다시 시도', loadCatalog),
      previewLink(),
    ]);
  }
}

async function runSearch() {
  searchRequest?.abort();
  const keyword = search.value.trim();
  if (!keyword || preview) {
    searchResults = null;
    renderCards();
    return;
  }
  searchRequest = new AbortController();
  const { signal } = searchRequest;
  try {
    const list = await requestApi(`performances?keyword=${encodeURIComponent(keyword)}`, { signal });
    if (signal.aborted || search.value.trim() !== keyword) return;
    searchResults = list;
  } catch {
    if (signal.aborted) return;
    searchResults = null;
  }
  renderCards();
}

function onSearchInput() {
  clearTimeout(searchTimer);
  searchRequest?.abort();
  searchResults = null;
  renderCards();
  if (search.value.trim() && !preview) searchTimer = setTimeout(runSearch, 300);
}

function renderSummary(performance) {
  const summary = element('div', 'detail-summary');
  const info = element('div');
  const meta = element('dl', 'detail-meta');
  for (const [label, value] of [
    ['공연장', performance.venueName || '미정'],
    ['공연 기간', dateRange(performance)],
  ]) {
    const row = element('div');
    row.append(element('dt', '', label), element('dd', '', value));
    meta.append(row);
  }
  info.append(
    element('span', 'genre', genreOf(performance)),
    element('h3', 'detail-title', performance.title),
    meta,
  );
  summary.append(posterFor(performance), info);
  detailSummary.replaceChildren(summary);
}

async function openPerformance(performance) {
  detailRequest?.abort();
  seatRequest?.abort();
  detailRequest = new AbortController();
  const { signal } = detailRequest;
  activePerformance = undefined;
  resetDeleteForm();
  resetScheduleForm();
  scheduleFeedback.textContent = '';
  seatSection.hidden = true;
  seats.replaceChildren();
  scheduleSection.hidden = true;
  showStatus(detailSummary, '공연 상세 정보를 불러오는 중입니다.');
  if (!dialog.open) dialog.showModal();
  dialog.scrollTop = 0;

  try {
    const detail = await getData(`performances/${performance.id}`, signal);
    if (signal.aborted) return;
    activePerformance = detail;
    updateAdminActions();
    renderSummary(detail);
    void loadSchedules(detail.id, signal);
  } catch (error) {
    if (signal.aborted) return;
    showStatus(detailSummary, error.message || '공연 상세 정보를 불러올 수 없습니다.', [
      button('button', '다시 시도', () => openPerformance(performance)),
    ]);
  }
}

async function loadSchedules(performanceId, detailSignal, selectedScheduleId) {
  scheduleRequest?.abort();
  scheduleRequest = new AbortController();
  const signal = AbortSignal.any([detailSignal, scheduleRequest.signal]);
  scheduleSection.hidden = false;
  showStatus(schedules, '회차를 불러오는 중입니다.');
  try {
    const list = await getData(`performances/${performanceId}/schedules`, signal);
    if (signal.aborted) return;
    if (!list.length) {
      showStatus(schedules, '등록된 회차가 없습니다.');
      return;
    }

    const options = element('div', 'schedule-list');
    for (const schedule of list) {
      const option = button('button schedule-button', scheduleTime(schedule.startAt), () => {
        for (const control of options.querySelectorAll('.schedule-button')) {
          control.setAttribute('aria-pressed', String(control === option));
        }
        loadSeats(schedule);
      });
      option.setAttribute('aria-pressed', String(schedule.id === selectedScheduleId));
      // 회차마다 서버 기준으로 예매 가능, 오픈 날짜, 마감을 표시 (좌석 현황은 어느 상태든 볼 수 있음)
      option.append(element('small', '', scheduleBooking(schedule).label));
      const row = element('div', 'schedule-card');
      row.append(option);
      if (!preview) {
        const actions = element('div', 'schedule-management');
        actions.hidden = !isAdmin();
        const edit = button('button', '회차 수정', () => showScheduleForm(schedule));
        const remove = button('button danger-button', '회차 삭제', () => confirmDelete(schedule, remove));
        edit.setAttribute('aria-label', `${scheduleTime(schedule.startAt)} 회차 수정`);
        remove.setAttribute('aria-label', `${scheduleTime(schedule.startAt)} 회차 삭제`);
        actions.append(edit, remove);
        row.append(actions);
      }
      options.append(row);
    }
    schedules.replaceChildren(options);
  } catch (error) {
    if (signal.aborted) return;
    showStatus(schedules, error.message || '회차를 불러올 수 없습니다.', [
      button('button', '다시 시도', () => loadSchedules(performanceId, detailSignal, selectedScheduleId)),
    ]);
  }
}

function renderSeats(list, schedule, { selectedIds = [], message = '' } = {}) {
  if (!list.length) {
    showStatus(seats, message || '등록된 좌석이 없습니다.');
    return;
  }
  const availableCount = list.filter((seat) => seat.available).length;
  // 예매 기간이 아닌 회차는 좌석 현황만 보여 주고 선택·예매는 막음 (서버에서 409가 나는 요청을 보내지 않도록)
  const booking = scheduleBooking(schedule);
  const key = element('div', 'seat-key');
  key.append(
    element('span', '', '선택 가능'),
    element('span', 'key-selected', '선택됨'),
    element('span', 'key-unavailable', '선택 불가'),
  );
  const grid = element('div', 'seat-grid');
  const requestedIds = new Set(selectedIds);
  const selected = new Map(list.filter((seat) => seat.available && requestedIds.has(seat.id))
    .map((seat) => [seat.id, seat]));
  const total = element('p', 'seat-total');
  const notice = element('p', 'seat-help seat-message', message);
  notice.setAttribute('role', 'status');
  total.setAttribute('role', 'status');
  const submitReservation = button('button button-primary reserve-button', '예매하기', submitSeats);

  function updateTotal() {
    const selectedSeats = [...selected.values()];
    const price = selectedSeats.reduce((sum, seat) => sum + seat.price, 0);
    const names = selectedSeats.map((seat) => seat.seatName).join(', ');
    total.textContent = names ? `${names} · ${selected.size}석 · ${numberFormat.format(price)}원` : '선택한 좌석 0석';
    submitReservation.disabled = !selected.size;
  }

  async function submitSeats() {
    if (preview || closeDetail.disabled || !selected.size) return;
    if (!isLoggedIn() || !accessToken()) {
      notice.textContent = '로그인한 뒤 예매해 주세요.';
      openLoginDialog();
      return;
    }

    const seatIds = [...selected.keys()];
    notice.textContent = '좌석을 확보하는 중입니다.';
    submitReservation.disabled = closeDetail.disabled = true;
    grid.inert = scheduleSection.inert = adminActions.inert = true;
    try {
      const reservation = await requestApi('reservations', {
        method: 'POST',
        authenticated: true,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ scheduleId: schedule.id, seatIds }),
      });
      await loadSeats(schedule, { reservation });
    } catch (error) {
      if (error.status === 409 && error.code === 'SEAT_ALREADY_RESERVED') {
        await loadSeats(schedule, {
          selectedIds: seatIds,
          message: '다른 사용자가 먼저 예매한 좌석이 있습니다. 남은 좌석을 확인해 다시 예매해 주세요.',
        });
      } else {
        notice.textContent = error.status === 401
          ? '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.'
          : error.message || '예매하지 못했습니다. 좌석을 확인하고 다시 시도해 주세요.';
        if (error.status === 401) openLoginDialog();
      }
    } finally {
      grid.inert = scheduleSection.inert = adminActions.inert = false;
      closeDetail.disabled = false;
      updateTotal();
    }
  }

  for (const seat of list) {
    const label = `${seat.seatName} · ${seat.grade}석 · ${numberFormat.format(seat.price)}원`;
    const option = button('seat', seat.seatName, () => {
      if (selected.has(seat.id)) {
        selected.delete(seat.id);
      } else if (selected.size < 3) {
        selected.set(seat.id, seat);
      } else {
        notice.textContent = '한 번에 최대 3석까지 선택할 수 있습니다.';
        return;
      }
      option.setAttribute('aria-pressed', String(selected.has(seat.id)));
      notice.textContent = '';
      updateTotal();
    });
    option.disabled = !seat.available;
    option.setAttribute('aria-label', label);
    option.setAttribute('aria-pressed', String(selected.has(seat.id)));
    option.title = label;
    grid.append(option);
  }

  const availability = booking.open
    ? `선택 가능 ${numberFormat.format(availableCount)}석 / 전체 ${numberFormat.format(list.length)}석`
    : booking.message;
  grid.inert = !booking.open;
  seats.replaceChildren(element('p', 'seat-help', availability), key, grid);
  if (booking.open && availableCount) {
    updateTotal();
    seats.append(total);
    if (!preview) seats.append(submitReservation);
  }
  seats.append(notice);
}

async function loadSeats(schedule, options = {}) {
  seatRequest?.abort();
  seatRequest = new AbortController();
  const { signal } = seatRequest;
  seatSection.hidden = false;
  const { reservation, message } = options;
  reservationFeedback.textContent = reservation
    ? `예매 #${reservation.reservationId} · 결제 대기 · ${reservation.seats.map((seat) => seat.seatName).join(', ')} · ${numberFormat.format(reservation.totalPrice)}원 · 결제 마감 ${scheduleTime(reservation.expiresAt)}`
    : '';
  // 예매 직후 결제 대기 상태면 바로 결제할 수 있도록 결제 버튼 표시
  if (reservation?.status === 'PENDING') {
    reservationFeedback.append(' ', button('button reservation-pay', '결제하기', () => openPayment(reservation, (payment) => {
      reservationFeedback.textContent = `예매 #${payment.reservationId} · 결제 완료 · 예매 확정 · ${numberFormat.format(payment.amount)}원`;
    })));
  }
  showStatus(seats, '좌석을 불러오는 중입니다.');
  try {
    const list = await getData(`schedules/${schedule.id}/seats`, signal);
    if (!signal.aborted) renderSeats(list, schedule, options);
  } catch (error) {
    if (signal.aborted) return;
    const loadError = error.message || '좌석을 불러올 수 없습니다.';
    showStatus(seats, [message, loadError].filter(Boolean).join(' '), [
      button('button', '다시 시도', () => loadSeats(schedule, options)),
    ]);
  }
}

function updateAdminActions() {
  const canManage = !preview && Boolean(activePerformance) && isAdmin();
  adminActions.hidden = !canManage;
  openScheduleForm.hidden = !canManage || !scheduleForm.hidden;
  if (!canManage) scheduleForm.hidden = true;
  for (const actions of schedules.querySelectorAll('.schedule-management')) actions.hidden = !canManage;
}

function resetDeleteForm() {
  deletingSchedule = undefined;
  deleteForm.hidden = true;
  openDelete.hidden = false;
  deleteError.textContent = '';
}

function confirmDelete(schedule, trigger) {
  if (closeDetail.disabled || !isAdmin()) return;
  resetScheduleForm();
  resetDeleteForm();
  deletingSchedule = schedule;
  deleteTrigger = trigger;
  deletePrompt.textContent = schedule
    ? `${scheduleTime(schedule.startAt)} 회차와 연결된 좌석을 삭제할까요? 삭제 후 복구할 수 없습니다.`
    : `‘${activePerformance.title}’ 공연을 삭제할까요? 삭제 후 복구할 수 없습니다.`;
  openDelete.hidden = true;
  deleteForm.hidden = false;
  cancelDelete.focus();
}

openDelete.addEventListener('click', () => confirmDelete(undefined, openDelete));
byId('edit-performance').addEventListener('click', () => {
  if (!closeDetail.disabled && activePerformance) showPerformanceForm(activePerformance);
});

cancelDelete.addEventListener('click', () => {
  resetDeleteForm();
  (deleteTrigger?.isConnected ? deleteTrigger : openDelete).focus();
});

deleteForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitDelete.disabled || submitSchedule.disabled || !activePerformance || !isAdmin()) return;
  const { id, title } = activePerformance;
  const schedule = deletingSchedule;
  deleteError.textContent = '';
  submitDelete.disabled = cancelDelete.disabled = closeDetail.disabled = openScheduleForm.disabled = true;
  seatSection.inert = true;
  try {
    const path = schedule ? `performances/${id}/schedules/${schedule.id}` : `performances/${id}`;
    await requestApi(path, { method: 'DELETE', authenticated: true });
    if (schedule) {
      resetDeleteForm();
      seatRequest?.abort();
      seatSection.hidden = true;
      scheduleFeedback.textContent = `${scheduleTime(schedule.startAt)} 회차를 삭제했습니다.`;
      void loadSchedules(id, detailRequest.signal);
      openScheduleForm.disabled = false;
      openScheduleForm.focus();
      return;
    }
    dialog.close();
    byId('catalog-feedback').textContent = `‘${title}’ 공연을 삭제했습니다.`;
    void loadCatalog();
  } catch (error) {
    deleteError.textContent = error.status === 401
      ? '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.'
      : error.message || `${schedule ? '회차' : '공연'}를 삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.`;
  } finally {
    submitDelete.disabled = cancelDelete.disabled = closeDetail.disabled = openScheduleForm.disabled = false;
    seatSection.inert = false;
  }
});

function resetScheduleForm() {
  editingSchedule = undefined;
  scheduleForm.reset();
  scheduleForm.hidden = true;
  scheduleError.textContent = '';
  updateAdminActions();
}

function renderScheduleSeatPreview() {
  scheduleSeatPreview.replaceChildren();
  const validDimensions = scheduleSeatRows.validity.valid && scheduleSeatsPerRow.validity.valid;
  scheduleSeatPreview.hidden = !validDimensions;
  if (!validDimensions) {
    scheduleSeatPreviewSummary.textContent = '행 수와 행당 좌석 수를 입력하면 배치를 미리 볼 수 있습니다.';
    return;
  }

  const rows = scheduleSeatRows.valueAsNumber;
  const seatsPerRow = scheduleSeatsPerRow.valueAsNumber;
  const grade = scheduleSeatGrade.value.trim();
  const price = scheduleSeatPrice.validity.valid
    ? `좌석당 ${numberFormat.format(scheduleSeatPrice.valueAsNumber)}원`
    : '가격 입력 필요';
  scheduleSeatPreviewSummary.textContent = `생성할 좌석 ${numberFormat.format(rows * seatsPerRow)}석 · ${grade || '등급 입력 필요'} · ${price}`;
  scheduleSeatPreview.style.setProperty('--seats-per-row', seatsPerRow);

  const previewSeats = document.createDocumentFragment();
  for (let row = 0; row < rows; row++) {
    const rowName = String.fromCharCode('A'.charCodeAt(0) + row);
    for (let number = 1; number <= seatsPerRow; number++) {
      previewSeats.append(element('span', 'seat', `${rowName}${number}`));
    }
  }
  scheduleSeatPreview.append(previewSeats);
}

scheduleForm.addEventListener('input', (event) => {
  if (event.target.closest('.schedule-seat-layout')) renderScheduleSeatPreview();
});

function showScheduleForm(schedule) {
  if (closeDetail.disabled || !isAdmin()) return;
  resetDeleteForm();
  resetScheduleForm();
  editingSchedule = schedule;
  const editing = Boolean(schedule);
  seatLayoutFields.hidden = seatLayoutFields.disabled = editing;
  submitSchedule.textContent = editing ? '수정하기' : '등록하기';
  scheduleDate.step = editing ? '1' : '60';
  if (editing) {
    scheduleDate.value = schedule.startAt;
    scheduleForm.elements.namedItem('status').value = schedule.status;
  } else {
    renderScheduleSeatPreview();
  }
  scheduleFeedback.textContent = '';
  scheduleForm.hidden = false;
  updateAdminActions();
  scheduleDate.focus();
}

openScheduleForm.addEventListener('click', () => showScheduleForm());

cancelSchedule.addEventListener('click', () => {
  resetScheduleForm();
  openScheduleForm.focus();
});

scheduleForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitSchedule.disabled || submitDelete.disabled || !activePerformance || !isAdmin()) return;

  const { id } = activePerformance;
  const { startAt, status } = Object.fromEntries(new FormData(scheduleForm));
  const editing = editingSchedule;
  const seatLayout = editing ? undefined : {
    rows: scheduleSeatRows.valueAsNumber,
    seatsPerRow: scheduleSeatsPerRow.valueAsNumber,
    grade: scheduleSeatGrade.value.trim(),
    price: scheduleSeatPrice.valueAsNumber,
  };
  scheduleError.textContent = '';
  if (seatLayout && !seatLayout.grade) {
    scheduleError.textContent = '좌석 등급을 입력해 주세요.';
    scheduleSeatGrade.focus();
    return;
  }
  submitSchedule.disabled = cancelSchedule.disabled = closeDetail.disabled = openDelete.disabled = true;
  seatSection.inert = true;
  try {
    const path = `performances/${id}/schedules`;
    const saved = await requestApi(editing ? `${path}/${editing.id}` : path, {
      method: editing ? 'PUT' : 'POST',
      authenticated: true,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ startAt, status, seatLayout }),
    });
    resetScheduleForm();
    openScheduleForm.focus();
    scheduleFeedback.textContent = seatLayout
      ? `${scheduleTime(saved.startAt)} 회차와 좌석 ${numberFormat.format(seatLayout.rows * seatLayout.seatsPerRow)}석을 등록했습니다.`
      : `${scheduleTime(saved.startAt)} 회차를 수정했습니다.`;
    void loadSchedules(id, detailRequest.signal, saved.id);
    void loadSeats(saved);
  } catch (error) {
    scheduleError.textContent = error.status === 401
      ? '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.'
      : error.message || '회차 정보를 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitSchedule.disabled = cancelSchedule.disabled = closeDetail.disabled = openDelete.disabled = false;
    seatSection.inert = false;
  }
});

dialog.addEventListener('cancel', (event) => {
  if (closeDetail.disabled) event.preventDefault();
});
dialog.addEventListener('close', () => {
  if (dialog.open) return;
  detailRequest?.abort();
  seatRequest?.abort();
});
document.addEventListener('account-changed', () => {
  updateAdminActions();
  void loadWishes();
});
search.addEventListener('input', onSearchInput);
document.addEventListener('performance-registered', ({ detail: performance }) => {
  search.value = '';
  searchResults = null;
  setView('all');
  byId('catalog-feedback').textContent = `‘${performance.title}’ 공연을 등록했습니다.`;
  byId('performances').scrollIntoView();
  void loadCatalog();
});
document.addEventListener('performance-updated', ({ detail: performance }) => {
  byId('catalog-feedback').textContent = `‘${performance.title}’ 공연을 수정했습니다.`;
  void loadCatalog();
  if (dialog.open && activePerformance?.id === performance.id) void openPerformance(performance);
});
document.addEventListener('kopis-imported', ({ detail }) => {
  search.value = '';
  searchResults = null;
  setView('all');
  byId('catalog-feedback').textContent = `KOPIS 공연 ${numberFormat.format(detail?.fetched ?? 0)}건을 가져왔습니다.`;
  void loadCatalog();
});
tabBookable.addEventListener('click', () => setView('bookable'));
tabAll.addEventListener('click', () => setView('all'));
tabWished.addEventListener('click', () => setView('wished'));
byId('nav-bookable').addEventListener('click', () => setView('bookable'));
byId('nav-all').addEventListener('click', () => setView('all'));
byId('preview-banner').hidden = !preview;
void loadCatalog();
