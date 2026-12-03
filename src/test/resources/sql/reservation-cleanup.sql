-- 동시성 테스트가 추가한 데이터(회원, 공연, 회차, 좌석, 예매)만 골라서 지움. 외래키 때문에 자식 테이블부터
DELETE FROM payment WHERE reservation_id IN (SELECT id FROM reservation WHERE schedule_id IN (1, 2));
DELETE FROM reservation_seat WHERE schedule_id IN (1, 2);
DELETE FROM reservation WHERE schedule_id IN (1, 2);
DELETE FROM seat WHERE id IN (1, 2, 3, 4, 5);
DELETE FROM schedule WHERE id IN (1, 2);
DELETE FROM performance WHERE id = 1;
DELETE FROM member WHERE id BETWEEN 1 AND 10;