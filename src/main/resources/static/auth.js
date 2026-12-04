import { accessToken, clearAccessToken, requestApi, saveAccessToken } from './api.js';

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
  const { name, email, password } = Object.fromEntries(new FormData(signupForm));
  signupError.textContent = '';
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

logout.addEventListener('click', () => {
  clearAccessToken();
  showAccount(null);
  openLogin.focus();
});

openProfile.addEventListener('click', async () => {
  profileRequest?.abort();
  profileRequest = new AbortController();
  const { signal } = profileRequest;
  profileStatus.textContent = '회원 정보를 불러오는 중입니다.';
  profileFields.hidden = true;
  profileDialog.showModal();
  try {
    const member = await requestApi('members/me', { authenticated: true, signal });
    if (signal.aborted) return;
    showAccount(member);
    profileName.textContent = member.name;
    profileEmail.textContent = member.email;
    profileRole.textContent = member.role === 'ADMIN' ? '관리자' : '일반 회원';
    profileStatus.textContent = '';
    profileFields.hidden = false;
  } catch (error) {
    if (signal.aborted) return;
    if (error.status === 401) showAccount(null);
    profileStatus.textContent = error.message || '회원 정보를 불러오지 못했습니다.';
  }
});

profileDialog.addEventListener('close', () => {
  if (!profileDialog.open) profileRequest?.abort();
});

openPerformanceForm.addEventListener('click', () => {
  performanceError.textContent = '';
  performanceDialog.showModal();
});

performanceDialog.addEventListener('cancel', (event) => {
  if (submitPerformance.disabled) event.preventDefault();
});
performanceDialog.addEventListener('close', () => performanceForm.reset());

performanceForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (submitPerformance.disabled) return;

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
  if (fields.posterUrl && !/^https?:\/\//i.test(fields.posterUrl)) {
    performanceError.textContent = '포스터 URL은 http 또는 https 주소로 입력해 주세요.';
    return;
  }

  performanceError.textContent = '';
  submitPerformance.disabled = closePerformanceForm.disabled = true;
  try {
    const performance = await requestApi('performances', {
      authenticated: true,
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(fields),
    });
    performanceDialog.close();
    document.dispatchEvent(new CustomEvent('performance-registered', { detail: performance }));
  } catch (error) {
    if (error.status === 401) showAccount(null);
    performanceError.textContent = error.status === 403
      ? '관리자 권한이 필요합니다. 권한이 변경됐다면 다시 로그인해 주세요.'
      : error.message || '공연을 등록하지 못했습니다. 잠시 후 다시 시도해 주세요.';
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

  const { from, to } = Object.fromEntries(new FormData(kopisForm));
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
  const days = (new Date(to) - new Date(from)) / 86400000;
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

if (new URLSearchParams(location.search).get('preview') !== '1') restoreAccount();
