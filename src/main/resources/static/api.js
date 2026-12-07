const tokenKey = 'ticketing.accessToken';

export function accessToken() {
  return sessionStorage.getItem(tokenKey);
}

export function saveAccessToken(token) {
  sessionStorage.setItem(tokenKey, token);
}

export function clearAccessToken() {
  sessionStorage.removeItem(tokenKey);
}

// 진행 중인 재발급 요청 (같은 탭에서 동시에 여러 번 재발급하지 않도록 공유)
let refreshing = null;

// refresh 토큰(HttpOnly 쿠키)으로 access 토큰 재발급. 성공하면 새 토큰, 실패하면 null
// usedToken : 401을 받은 요청이 보냈던 access 토큰
export function refreshAccessToken(usedToken = null) {
  // 다른 요청이 이미 재발급해서 토큰이 바뀌었으면 다시 재발급하지 않고 그 토큰을 사용
  const current = accessToken();
  if (current && current !== usedToken) return Promise.resolve(current);

  // 같은 탭 : 진행 중인 재발급이 있으면 그 결과를 같이 기다림 (single-flight)
  refreshing ??= withRefreshLock(requestNewAccessToken).finally(() => {
    refreshing = null;
  });
  return refreshing;
}

// 여러 탭 : 브라우저 잠금(Web Locks)으로 재발급을 한 번에 하나씩 실행
// 쿠키는 요청을 보내는 순간에 읽히므로, 앞 탭이 교체한 새 refresh 토큰으로 다음 탭이 재발급함
// 같은 refresh 토큰이 동시에 두 번 전송되지 않아서 서버의 재사용 감지에 걸리지 않음
function withRefreshLock(task) {
  return navigator.locks ? navigator.locks.request('ticketing.refresh', task) : task();
}

async function requestNewAccessToken() {
  try {
    const response = await fetch('/api/v1/auth/token/refresh', {
      method: 'POST',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    });
    const result = response.ok ? await response.json() : null;
    if (typeof result?.accessToken === 'string' && result.accessToken) {
      saveAccessToken(result.accessToken);
      return result.accessToken;
    }
  } catch {
    // 네트워크 오류도 재발급 실패로 처리
  }
  // 재발급 실패(만료, 로그아웃, 재사용 감지 등) : 다시 시도하지 않고 로그아웃 상태로
  clearAccessToken();
  return null;
}

export async function requestApi(path, { authenticated = false, ...options } = {}) {
  const url = new URL(`/api/v1/${path}`, location.origin);
  if (url.origin !== location.origin || !url.pathname.startsWith('/api/v1/')) {
    throw new Error('지원하지 않는 API 주소입니다.');
  }

  const headers = new Headers(options.headers);
  headers.set('Accept', 'application/json');
  let token = authenticated ? accessToken() : null;
  if (authenticated) {
    if (!token) throw Object.assign(new Error('로그인이 필요합니다.'), { status: 401 });
    headers.set('Authorization', `Bearer ${token}`);
  }

  let response = await fetch(url, { cache: 'no-store', ...options, headers });

  // access 토큰이 만료되면(401) 재발급 후 원래 요청을 한 번만 다시 보냄
  if (response.status === 401 && token) {
    token = await refreshAccessToken(token);
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
      response = await fetch(url, { cache: 'no-store', ...options, headers });
    }
  }

  if (response.ok) return response.status === 204 ? null : response.json();

  if (response.status === 401 && token && token === accessToken()) clearAccessToken();
  const error = await response.json().catch(() => null);
  const fieldMessage = Object.values(error?.fieldErrors ?? {})[0];
  throw Object.assign(new Error(fieldMessage || error?.message || ''), {
    status: response.status,
    code: error?.code,
  });
}
