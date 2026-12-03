-- 동시성 테스트용 추가 회원 (회원 1, 2는 reservation-fixture.sql)
INSERT INTO member (id, email, password, name, role)
VALUES (3, 'user3@test.com', 'pw', '회원3', 'USER'),
       (4, 'user4@test.com', 'pw', '회원4', 'USER'),
       (5, 'user5@test.com', 'pw', '회원5', 'USER'),
       (6, 'user6@test.com', 'pw', '회원6', 'USER'),
       (7, 'user7@test.com', 'pw', '회원7', 'USER'),
       (8, 'user8@test.com', 'pw', '회원8', 'USER'),
       (9, 'user9@test.com', 'pw', '회원9', 'USER'),
       (10, 'user10@test.com', 'pw', '회원10', 'USER');