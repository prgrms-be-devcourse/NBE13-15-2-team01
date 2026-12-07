import { element } from './dom.js';

// 공연 포스터 표시 규칙 (공연 목록·상세와 내 예매 상세에서 함께 사용)
// 포스터가 없거나 불러오지 못하면 장르별 기본 이미지를 보여 줌

const covers = new Map([
  ['뮤지컬', 'images/musical.jpg'],
  ['연극', 'images/play.jpg'],
  ['콘서트', 'images/concert.jpg'],
]);

export function genreOf(performance) {
  return performance.genre?.trim() || '기타';
}

// performance : genre, posterUrl을 가진 객체
export function posterFor(performance, lazy = false) {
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
      // 주소 형식이 잘못되면 장르별 기본 이미지 유지
    }
  }
  frame.append(img);
  return frame;
}
