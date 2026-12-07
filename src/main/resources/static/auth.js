import { accessToken, clearAccessToken, refreshAccessToken, requestApi, saveAccessToken } from './api.js';

const openLogin = document.getElementById('open-login');
const closeLogin = document.getElementById('close-login');
const dialog = document.getElementById('login-dialog');
const form = document.getElementById('login-form');
const submit = document.getElementById('submit-login');
const errorMessage = document.getElementById('login-error');
const account = document.getElementById('account');
const accountName = document.getElementById('account-name');
const logout = document.getElementById('logout');
const loginNotice = document.getElementById('login-notice');
const openSignup = document.getElementById('open-signup');
const closeSignup = document.getElementById('close-signup');
const signupDialog = document.getElementById('signup-dialog');
const signupForm = document.getElementById('signup-form');
const submitSignup = document.getElementById('submit-signup');
const signupError = document.getElementById('signup-error');
const openPerformanceForm = document.getElementById('open-performance-form');
const closePerformanceForm = document.getElementById('close-performance-form');
const performanceDialog = document.getElementById('performance-form-dialog');
const performanceForm = document.getElementById('performance-form');
const submitPerformance = document.getElementById('submit-performance');
const performanceError = document.getElementById('performance-form-error');
const openKopisImport = document.getElementById('open-kopis-import');
const closeKopisImport = document.getElementById('close-kopis-import');
const kopisDialog = document.getElementById('kopis-import-dialog');
const kopisForm = document.getElementById('kopis-import-form');
const submitKopis = document.getElementById('submit-kopis-import');
const kopisStatus = document.getElementById('kopis-import-status');
const kopisError = document.getElementById('kopis-import-error');
const openProfile = document.getElementById('open-profile');
const profileDialog = document.getElementById('profile-dialog');
const profileStatus = document.getElementById('profile-status');
const profileFields = document.getElementById('profile-fields');
const profileName = document.getElementById('profile-name');
const profileEmail = document.getElementById('profile-email');
const profileRole = document.getElementById('profile-role');
const profileForms = document.getElementById('profile-forms');
const nameForm = document.getElementById('name-form');
const submitName = document.getElementById('submit-name');
const nameStatus = document.getElementById('name-status');
const nameError = document.getElementById('name-error');
const passwordForm = document.getElementById('password-form');
const submitPassword = document.getElementById('submit-password');
const passwordStatus = document.getElementById('password-status');
const passwordError = document.getElementById('password-error');

let profileRequest;
let currentMember;

export function isLoggedIn() {
  return Boolean(currentMember);
}

export function isAdmin() {
  return currentMember?.role === 'ADMIN';
}

function showAccount(member) {
  currentMember = member;
  openLogin.hidden = Boolean(member);
  openSignup.hidden = Boolean(member);
  account.hidden = !member;
  openPerformanceForm.hidden = !isAdmin();
  openKopisImport.hidden = !isAdmin();
  accountName.textContent = member?.name ?? '';
  accountName.title = accountName.textContent;
  document.dispatchEvent(new Event('account-changed'));
}

async function restoreAccount() {
  // 탭을 새로 열면 access 토큰(sessionStorage)이 없으므로 refresh 토큰 쿠키로 재발급을 먼저 시도
  if (!accessToken()) await refreshAccessToken();
  if (accessToken()) {
    try {
      showAccount(await requestApi('members/me', { authenticated: true }));
      return;
    } catch {
      // Keep the login button available when the previous account can't be restored.
    }
  }
  showAccount(null);
}

export function openLoginDialog() {
  errorMessage.textContent = '';
  loginNotice.textContent = '';
  if (!dialog.open) dialog.showModal();
}

openLogin.addEventListener('click', openLoginDialog);

dialog.addEventListener('cancel', (event) => {
  if (submit.disabled) event.preventDefault();
});
dialog.addEventListener('close', () => form.reset());

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submit.disabled) return;
  const { email, password } = Object.fromEntries(new FormData(form));
  errorMessage.textContent = '';
  submit.disabled = closeLogin.disabled = true;
  try {
    /** @type {{accessToken: string, member: {name: string, role: string}} | null} */
    const result = await requestApi('auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: email.trim(), password }),
    });
    if (typeof result?.accessToken !== 'string' || !result.accessToken.trim() || !result.member) {
      errorMessage.textContent = '로그인 응답에서 토큰과 회원 정보를 확인할 수 없습니다.';
      return;
    }
    saveAccessToken(result.accessToken);
    showAccount(result.member);
    dialog.close();
    logout.focus();
  } catch (error) {
    errorMessage.textContent = error.message || '로그인할 수 없습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submit.disabled = closeLogin.disabled = false;
  }
});

openSignup.addEventListener('click', () => {
  signupError.textContent = '';
  signupDialog.showModal();
});

signupDialog.addEventListener('cancel', (event) => {
  if (submitSignup.disabled) event.preventDefault();
});
signupDialog.addEventListener('close', () => signupForm.reset());

signupForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitSignup.disabled) return;
  const { name, email, password, passwordConfirm } = Object.fromEntries(new FormData(signupForm));
  signupError.textContent = '';
  // 비밀번호 확인 : 입력 실수를 막는 화면 기능이라 프론트에서만 비교하고 서버에는 보내지 않음
  if (password !== passwordConfirm) {
    signupError.textContent = '비밀번호가 서로 일치하지 않습니다.';
    return;
  }
  submitSignup.disabled = closeSignup.disabled = true;
  try {
    const member = await requestApi('members', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: name.trim(), email: email.trim(), password }),
    });
    signupDialog.close();
    form.elements.namedItem('email').value = member.email;
    errorMessage.textContent = '';
    loginNotice.textContent = '가입이 완료됐습니다. 비밀번호를 입력해 로그인해 주세요.';
    dialog.showModal();
    form.elements.namedItem('password').focus();
  } catch (error) {
    signupError.textContent = error.message || '회원가입에 실패했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitSignup.disabled = closeSignup.disabled = false;
  }
});

logout.addEventListener('click', async () => {
  logout.disabled = true;
  try {
    // 서버에서 refresh 토큰을 지우고 쿠키를 만료시킴
    await requestApi('auth/logout', { method: 'POST' });
  } catch {
    // 서버 호출이 실패해도 화면은 로그아웃 상태로 바꿈
  } finally {
    logout.disabled = false;
  }
  clearAccessToken();
  showAccount(null);
  openLogin.focus();
});

// 내 정보 창에 회원 정보를 채움
function showProfile(member) {
  profileName.textContent = member.name;
  profileEmail.textContent = member.email;
  profileRole.textContent = member.role === 'ADMIN' ? '관리자' : '일반 회원';
  nameForm.elements.namedItem('name').value = member.name;
}

openProfile.addEventListener('click', async () => {
  profileRequest?.abort();
  profileRequest = new AbortController();
  const { signal } = profileRequest;
  profileStatus.textContent = '회원 정보를 불러오는 중입니다.';
  profileFields.hidden = true;
  profileForms.hidden = true;
  resetProfileForms();
  profileDialog.showModal();
  try {
    const member = await requestApi('members/me', { authenticated: true, signal });
    if (signal.aborted) return;
    showAccount(member);
    showProfile(member);
    profileStatus.textContent = '';
    profileFields.hidden = false;
    profileForms.hidden = false;
  } catch (error) {
    if (signal.aborted) return;
    if (error.status === 401) showAccount(null);
    profileStatus.textContent = error.message || '회원 정보를 불러오지 못했습니다.';
  }
});

profileDialog.addEventListener('close', () => {
  if (!profileDialog.open) profileRequest?.abort();
});

profileDialog.addEventListener('cancel', (event) => {
  if (submitName.disabled || submitPassword.disabled) event.preventDefault();
});

function resetProfileForms() {
  passwordForm.reset();
  nameStatus.textContent = nameError.textContent = '';
  passwordStatus.textContent = passwordError.textContent = '';
}

// 이름 수정 : PUT /api/v1/members/me
nameForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitName.disabled) return;
  const name = nameForm.elements.namedItem('name').value.trim();
  nameStatus.textContent = nameError.textContent = '';
  if (!name) {
    nameError.textContent = '이름을 입력해 주세요.';
    return;
  }
  submitName.disabled = true;
  try {
    const member = await requestApi('members/me', {
      authenticated: true,
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    });
    // 헤더의 이름과 내 정보 창을 수정된 정보로 갱신
    showAccount(member);
    showProfile(member);
    nameStatus.textContent = '이름이 변경됐습니다.';
  } catch (error) {
    if (error.status === 401) showAccount(null);
    nameError.textContent = error.message || '이름을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitName.disabled = false;
  }
});

// 비밀번호 변경 : PUT /api/v1/members/me/password
passwordForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitPassword.disabled) return;
  const { currentPassword, newPassword, newPasswordConfirm } = Object.fromEntries(new FormData(passwordForm));
  passwordStatus.textContent = passwordError.textContent = '';
  if (newPassword !== newPasswordConfirm) {
    passwordError.textContent = '새 비밀번호가 서로 일치하지 않습니다.';
    return;
  }
  submitPassword.disabled = true;
  try {
    const result = await requestApi('members/me/password', {
      authenticated: true,
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ currentPassword, newPassword }),
    });
    // 비밀번호를 바꾸면 이전 토큰이 무효가 되므로 응답으로 받은 새 access 토큰을 저장
    // (새 refresh 토큰은 서버가 쿠키로 내려줌)
    saveAccessToken(result.accessToken);
    passwordForm.reset();
    passwordStatus.textContent = '비밀번호가 변경됐습니다. 다른 기기에서는 다시 로그인해야 합니다.';
  } catch (error) {
    if (error.status === 401) showAccount(null);
    passwordError.textContent = error.message || '비밀번호를 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitPassword.disabled = false;
  }
});

let editingPerformance;

export function showPerformanceForm(performance) {
  if (!isAdmin() || performanceDialog.open) return;
  editingPerformance = performance;
  performanceForm.reset();
  const genre = performanceForm.elements.namedItem('genre');
  genre.querySelector('[data-existing-genre]')?.remove();
  genre.required = !performance;
  genre.options[0].disabled = !performance;
  genre.options[0].textContent = performance ? '장르 없음' : '장르를 선택해 주세요';
  genre.labels[0].textContent = performance ? '장르' : '장르 (필수)';
  if (performance?.genre && !Array.from(genre.options).some((option) => option.value === performance.genre)) {
    const option = new Option(performance.genre, performance.genre);
    option.dataset.existingGenre = '';
    genre.add(option);
  }
  performanceForm.elements.namedItem('posterUrl').type = performance ? 'text' : 'url';
  for (const name of ['title', 'genre', 'venueName', 'startDate', 'endDate', 'posterUrl']) {
    performanceForm.elements.namedItem(name).value = performance?.[name] ?? '';
  }
  const label = performance ? '수정' : '등록';
  document.getElementById('performance-form-heading').textContent = `공연 ${label}`;
  submitPerformance.textContent = `${label}하기`;
  closePerformanceForm.setAttribute('aria-label', `공연 ${label} 창 닫기`);
  performanceError.textContent = '';
  performanceDialog.showModal();
}

openPerformanceForm.addEventListener('click', () => showPerformanceForm());

performanceDialog.addEventListener('cancel', (event) => {
  if (submitPerformance.disabled) event.preventDefault();
});
performanceDialog.addEventListener('close', () => performanceForm.reset());

performanceForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitPerformance.disabled || !isAdmin()) return;

  const values = Array.from(new FormData(performanceForm), ([key, value]) => [key, value.trim()]);
  const fields = Object.fromEntries(values.filter(([, value]) => value));
  if (!fields.title) {
    performanceError.textContent = '공연명을 입력해 주세요.';
    return;
  }
  if (fields.startDate && fields.endDate && fields.endDate < fields.startDate) {
    performanceError.textContent = '종료일은 시작일과 같거나 이후여야 합니다.';
    return;
  }
  if (fields.posterUrl && fields.posterUrl !== editingPerformance?.posterUrl?.trim()
      && (!/^https?:\/\//i.test(fields.posterUrl) || !URL.canParse(fields.posterUrl))) {
    performanceError.textContent = '포스터 URL은 http 또는 https 주소로 입력해 주세요.';
    return;
  }

  performanceError.textContent = '';
  submitPerformance.disabled = closePerformanceForm.disabled = true;
  try {
    const editing = Boolean(editingPerformance);
    const performance = await requestApi(editing ? `performances/${editingPerformance.id}` : 'performances', {
      authenticated: true,
      method: editing ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(fields),
    });
    performanceDialog.close();
    document.dispatchEvent(new CustomEvent(editing ? 'performance-updated' : 'performance-registered', { detail: performance }));
  } catch (error) {
    if (error.status === 401) showAccount(null);
    performanceError.textContent = error.status === 403
      ? '관리자 권한이 필요합니다. 권한이 변경됐다면 다시 로그인해 주세요.'
      : error.message || '공연 정보를 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.';
  } finally {
    submitPerformance.disabled = closePerformanceForm.disabled = false;
  }
});

const maxKopisDays = 31;

function isoDate(date) {
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

openKopisImport.addEventListener('click', () => {
  const today = new Date();
  const later = new Date(today);
  later.setDate(later.getDate() + 13);
  kopisForm.elements.namedItem('from').value = isoDate(today);
  kopisForm.elements.namedItem('to').value = isoDate(later);
  kopisStatus.textContent = '';
  kopisError.textContent = '';
  kopisDialog.showModal();
});

kopisDialog.addEventListener('cancel', (event) => {
  if (submitKopis.disabled) event.preventDefault();
});

kopisForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitKopis.disabled || !isAdmin()) return;

  const fields = new FormData(kopisForm);
  const from = String(fields.get('from') ?? '');
  const to = String(fields.get('to') ?? '');
  kopisStatus.textContent = '';
  kopisError.textContent = '';
  if (!from || !to) {
    kopisError.textContent = '시작일과 종료일을 입력해 주세요.';
    return;
  }
  if (to < from) {
    kopisError.textContent = '종료일은 시작일과 같거나 이후여야 합니다.';
    return;
  }
  const days = (Date.parse(to) - Date.parse(from)) / 86400000;
  if (days > maxKopisDays - 1) {
    kopisError.textContent = `한 번에 최대 ${maxKopisDays}일까지 가져올 수 있습니다.`;
    return;
  }

  submitKopis.disabled = closeKopisImport.disabled = true;
  kopisStatus.textContent = 'KOPIS에서 공연을 가져오는 중입니다. 창을 닫지 말고 기다려 주세요.';
  try {
    const query = new URLSearchParams({ from, to });
    const result = await requestApi(`admin/kopis/import?${query}`, {
      authenticated: true,
      method: 'POST',
    });
    const formatNumber = (value) => Number(value ?? 0).toLocaleString('ko-KR');
    kopisStatus.textContent = `가져오기가 끝났습니다. 가져온 공연 ${formatNumber(result?.fetched)}건 (신규 ${formatNumber(result?.created)}건, 갱신 ${formatNumber(result?.updated)}건)`;
    document.dispatchEvent(new CustomEvent('kopis-imported', { detail: result }));
  } catch (error) {
    kopisStatus.textContent = '';
    if (error.status === 401) showAccount(null);
    if (error.status === 401) {
      kopisError.textContent = '로그인 시간이 만료됐습니다. 다시 로그인해 주세요.';
    } else if (error.status === 403) {
      kopisError.textContent = '관리자 권한이 필요합니다. 권한이 변경됐다면 다시 로그인해 주세요.';
    } else if (error.status === 502) {
      kopisError.textContent = 'KOPIS에서 데이터를 가져오지 못했습니다. 잠시 후 더 짧은 기간으로 다시 시도해 주세요.';
    } else {
      kopisError.textContent = error.message || '공연을 가져오지 못했습니다. 잠시 후 다시 시도해 주세요.';
    }
  } finally {
    submitKopis.disabled = closeKopisImport.disabled = false;
  }
});

if (new URLSearchParams(location.search).get('preview') !== '1') void restoreAccount();
