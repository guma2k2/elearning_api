# 015: Thông báo qua email và realtime

**Trạng thái:** thuan đã duyệt ngày 2026-12-27. Các lựa chọn nằm ở phần "Câu hỏi đã chốt". Bản chính là bản tiếng Anh `015-notifications.md`.
**Module:** `notification`, `discussion`, `course`, `order`, `payment`, `identity` (phiên đăng nhập), `common` (WebSocket và setting)
**Liên quan:** "Quy tắc 008-3" nghĩa là quy tắc 3 của `docs/specs/008-system-settings.md`. Spec này thay phần về vai trò của quy tắc 005-21 và tiêu chí "Updating a staff user's name or role ends no sessions" trong spec 005: từ nay, đổi vai trò của staff sẽ kết thúc phiên (quy tắc 3).

Spec gồm mọi phần liên quan đến thông báo, chia thành 3 phần và làm trong 2 pull request: phần A trước, sau đó phần B và C cùng nhau:

- **A. Bảo mật WebSocket:** phải đăng nhập mới kết nối được, và chỉ nghe được kênh mình có quyền. Làm trước tiên, vì phần B dùng lại kết nối này.
- **B. Thông báo:** lưu, hiện ở chuông, đẩy realtime và gửi email.
- **C. Setting:** admin bật, tắt từng loại thông báo. Nằm trong cùng pull request với phần B.

| API | Endpoint | Ai | Thay đổi |
|---|---|---|---|
| Kết nối realtime | `/ws`, `/sockjs/ws` | Người đã đăng nhập | Cần token khi kết nối |
| Nghe câu trả lời mới | `/topic/questions/{questionId}` | Người có quyền vào khóa học | Kiểm tra quyền. Server tự gửi tin |
| Gửi tin từ client | `/app/chat/{questionId}` | | **Bỏ** |
| Nghe thông báo của mình | `/user/queue/notifications` | Người đã đăng nhập | **Mới** |
| Danh sách thông báo | `GET /api/v1/notifications` | Người đã đăng nhập | **Mới** |
| Số chưa đọc | `GET /api/v1/notifications/unread-count` | Người đã đăng nhập | **Mới** |
| Đánh dấu đã đọc một thông báo | `PUT /api/v1/notifications/{id}/read` | Người đã đăng nhập | **Mới** |
| Đánh dấu đã đọc tất cả | `PUT /api/v1/notifications/read` | Người đã đăng nhập | **Mới** |
| Xem, sửa setting thông báo | `GET`, `PUT /api/v1/admin/settings/notifications` | Admin | **Mới** |

## Bối cảnh

Các điểm dưới đây đọc từ code trên `dev`.

- **Kênh WebSocket không cần đăng nhập.** Ai cũng nghe được câu trả lời của một câu hỏi, và tin có kèm email người trả lời. Spec 003 đã ghi rủi ro này và để lại cho một spec riêng.
- **Ai cũng gửi được tin giả** dưới tên người khác, qua `/app/chat/{questionId}`. Client cũng gửi thẳng được vào `/topic/questions/{questionId}`, nên chỉ xóa `MessageController` là chưa đủ.
- **Server không tự gửi câu trả lời mới.** Sau khi lưu, client phải tự gửi lại nội dung đó vào kênh.
- **Chưa có thông báo nào ngoài 4 loại email tài khoản:** mã xác thực (đăng ký và quên mật khẩu), mật khẩu tự sinh, đổi email và bật MFA.
- **Học viên và staff có thể dùng chung một email,** vì hai loại tài khoản nằm ở hai bảng. Không thể dùng email để xác định ai nhận thông báo.

## Đã quyết định

- Thông báo gồm cả email và realtime.
- "Có câu hỏi mới" là loại quan trọng, nên có ngay từ đầu.
- Gộp mọi phần về thông báo vào một spec, và không gồm thay đổi ở website.
- Link trong email lấy từ biến cấu hình, tạm mở trang chủ cho đến khi website xong.

## Thuật ngữ

- **Tài khoản:** một học viên hoặc một staff. Học viên số 5 và staff số 5 là hai tài khoản khác nhau.
- **Staff:** instructor hoặc admin, lưu trong bảng `user`.
- **Loại thông báo:** một trong 5 loại ở quy tắc 12.
- **Thông báo trong app:** thông báo hiện ở chuông, và được đẩy realtime nếu người nhận đang mở web.
- **Chủ khóa học:** staff tạo khóa học đó.
- **Đang hoạt động:** tài khoản không bị admin vô hiệu hóa.

## Làm

- Chặn người chưa đăng nhập và người không có quyền khỏi kênh realtime.
- Kết thúc phiên đăng nhập của staff khi admin đổi vai trò của họ.
- Để server tự gửi câu trả lời mới sau khi lưu.
- Lưu thông báo và trạng thái đã đọc, để người không mở web lúc đó vẫn thấy.
- Gửi 5 loại thông báo qua email và trong app.
- Cho admin bật, tắt email và realtime của từng loại.
- Cập nhật `docs/main-flows.md` và `docs/system-design`, vì nếu không chúng sẽ mô tả cách hoạt động cũ.

## Không làm

- Không cho từng người tự tắt thông báo của mình. Setting áp dụng cho cả hệ thống.
- Không gộp nhiều thông báo thành một email mỗi ngày.
- Không làm push notification trên điện thoại hay trình duyệt, không SMS.
- Không thông báo khi có chứng chỉ, có học viên mới, đã trả tiền instructor, hoặc có khóa chờ duyệt.
- Không cho tắt 4 loại email tài khoản đang có, và không đổi cách gửi chúng.
- Không cho admin sửa nội dung email.
- Không xóa thông báo, kể cả thông báo cũ.
- Không tạo thông báo cho các sự kiện trước khi deploy.
- Không chuyển sang Pusher, và không hỗ trợ nhiều instance backend.
- Không phân trang hay kiểm tra nội dung Q&A, và không bỏ email khỏi các API Q&A. Các phần đó thuộc spec riêng.
- Không gồm thay đổi ở website. Phần đó sẽ cập nhật sau.
- Không thêm dependency vào `pom.xml`.

## Quy tắc

### A. Bảo mật WebSocket

**Kết nối**

1. Client gửi token trong header `Authorization: Bearer <token>` của lệnh STOMP `CONNECT`. Token được kiểm tra giống như với REST API. Thiếu token thì lỗi là `unauthenticated`. Token sai, hết hạn, phiên đã kết thúc hoặc tài khoản bị vô hiệu hóa thì lỗi là `invalid_token`.
2. Cả `/ws` và `/sockjs/ws` theo cùng quy tắc.
3. Khi phiên đăng nhập kết thúc hoặc hết hạn, mọi kết nối của phiên đó bị đóng trong vòng 1 phút. Phiên kết thúc khi đăng xuất, đổi mật khẩu, đổi email hoặc bị vô hiệu hóa, theo spec 005. Từ nay, khi admin đổi vai trò của một staff, mọi phiên của người đó cũng kết thúc và họ phải đăng nhập lại. Cập nhật mà vai trò giữ nguyên thì không kết thúc phiên nào.

**Nghe kênh**

4. Chỉ nghe được hai kênh:

| Kênh | Ai |
|---|---|
| `/topic/questions/{questionId}` | Học viên đã ghi danh khóa học đó, chủ khóa học và admin |
| `/user/queue/notifications` | Mọi tài khoản, chỉ nhận thông báo của chính mình |

5. Kênh khác, và kênh có ký tự đại diện như `/topic/questions/*`, trả về lỗi `unauthorized`. Câu hỏi không tồn tại trả về `question_lecture_not_found`. Học viên chưa ghi danh nhận `course_not_enrolled`.
6. Lỗi ở quy tắc 1, 5 và 7 được gửi bằng lệnh STOMP `ERROR` với mã lỗi trong header `message`, rồi server đóng kết nối.

**Gửi tin**

7. Client không gửi được tin vào bất kỳ kênh nào. Gửi thì nhận `unauthorized`. Đường `/app/chat/{questionId}` bị bỏ.
8. Khi một câu trả lời mới được lưu, server gửi nó đến `/topic/questions/{questionId}`. Nếu không lưu được thì không gửi gì. Sửa hoặc xóa câu trả lời không gửi tin, như hiện tại.
9. Tin giữ dạng như hiện tại, nhưng `user` không còn `email`.
10. Tin này là nội dung của trang Q&A, không phải thông báo. Setting ở phần C không tắt nó.
11. Gửi realtime bị lỗi không làm hỏng việc lưu câu trả lời.

### B. Thông báo

**Loại thông báo và người nhận**

12. Có 5 loại:

| `type` | Khi nào | Ai nhận |
|---|---|---|
| `PURCHASE_COMPLETED` | Đơn hàng thành công và có ít nhất một khóa mới, kể cả đơn 0đ | Học viên mua |
| `NEW_QUESTION` | Học viên đặt câu hỏi mới | Chủ khóa học |
| `NEW_ANSWER` | Có câu trả lời mới | Xem quy tắc 13 |
| `COURSE_REVIEWED` | Admin duyệt, từ chối, hoặc gỡ một khóa đang bán | Chủ khóa học |
| `PAYMENT_ACTION_REQUIRED` | Có khoản cần admin xử lý, xem quy tắc 15 | Mọi admin đang hoạt động |

13. Với `NEW_ANSWER`:
    - Người khác trả lời thì học viên đặt câu hỏi nhận thông báo.
    - Chính học viên đặt câu hỏi viết tiếp thì chủ khóa học nhận thông báo.
    - Những người khác từng trả lời câu hỏi đó không nhận gì.
14. Với `COURSE_REVIEWED`, thông báo khác nhau theo kết quả: `APPROVED`, `REFUSED` hoặc `TAKEN_DOWN`. Hai kết quả sau có kèm lý do admin nhập. Admin duyệt lại một khóa vẫn đang bán thì không gửi thông báo.
15. `PAYMENT_ACTION_REQUIRED` được gửi khi có một mục mới trong một trong ba danh sách admin đang có:

| `kind` | Khi nào | Danh sách |
|---|---|---|
| `REFUND` | Học viên trả tiền cho khóa đã có, nên phải hoàn tiền | `GET /api/v1/admin/payments/refunds` |
| `REVIEW` | Thanh toán bị nghi ngờ gian lận, đã bị ngân hàng trừ tiền nhưng không thành công ở VNPay, sai số tiền, hoặc không có kết quả từ VNPay | `GET /api/v1/admin/payments/reviews` |
| `TRANSACTION` | Tiền về nhưng không khớp đơn nào, hoặc đơn đã được trả rồi | `GET /api/v1/admin/payments/transactions` |

16. Mỗi khoản có hai vấn đề thì có hai thông báo. Một khoản được mở kiểm tra lại sau khi đã đóng thì có thông báo mới. Một giao dịch quay lại danh sách sau khi admin đã gán nó cho một đơn cũng có thông báo mới.
17. Với `NEW_ANSWER` và `COURSE_REVIEWED`, người vừa trả lời hoặc duyệt không tự nhận thông báo. Ví dụ admin duyệt khóa của chính mình.
18. Tài khoản không hoạt động lúc xử lý sự kiện thì không nhận gì, và cũng không nhận bù sau khi được mở lại.
19. Sửa câu hỏi hay câu trả lời không tạo thông báo.

**Lưu và gửi**

20. Chỉ tạo thông báo khi việc gây ra nó đã lưu xong. Lỗi khi tạo hoặc gửi thông báo không làm hỏng việc đó và không làm request chậm đi.
21. Mỗi tài khoản nhận tối đa một thông báo cho mỗi sự kiện, kể cả khi hệ thống xử lý lại sự kiện đó.
22. Khi `realtime` của loại đó đang bật, thông báo hiện ở chuông và được đẩy đến mọi tab đang kết nối của người nhận. Khi tắt, thông báo không hiện ở cả hai nơi.
23. Khi `email` của loại đó đang bật, người nhận được gửi một email, dù đang mở web hay không. Email gửi đến địa chỉ của tài khoản tại lúc gửi.
24. Email gửi lỗi thì ghi log và không gửi lại, như các email hiện tại. Thông báo trong app không bị ảnh hưởng, và ngược lại.
25. Thông báo giữ nguyên tên khóa, tên bài và nội dung tại lúc tạo, dù sau đó chúng bị sửa hoặc xóa.

**Nội dung**

26. API và realtime trả về `type` và `data`. Client tự hiện câu chữ theo ngôn ngữ của mình. `data` gồm:

| `type` | `data` |
|---|---|
| `PURCHASE_COMPLETED` | `order_id`, `courses` gồm `id`, `title`, `slug` |
| `NEW_QUESTION` | `course_id`, `course_title`, `course_slug`, `lecture_id`, `lecture_title`, `question_id`, `question_title`, `actor_name`, `excerpt` |
| `NEW_ANSWER` | Như `NEW_QUESTION` |
| `COURSE_REVIEWED` | `course_id`, `course_title`, `result`, `reason` |
| `PAYMENT_ACTION_REQUIRED` | `kind`, `payment_id`, `order_id`, `transaction_id`, `amount` |

27. `excerpt` là tối đa 200 ký tự đầu của mô tả câu hỏi hoặc của câu trả lời. `actor_name` là họ tên người viết. Trường không có giá trị là null.
28. `amount` là số tiền cần hoàn (`REFUND`), số tiền của đơn (`REVIEW`) hoặc số tiền nhận được (`TRANSACTION`).
29. Email viết bằng tiếng Anh như 4 email hiện có. Email có cùng thông tin với `data` và một nút mở website.
    Link của nút lấy từ 5 biến cấu hình, mặc định đều là trang chủ (`ui.url`). Khi website xong thì chỉ cần đổi giá trị biến, không sửa code. Link có thể chứa các chỗ trống trong bảng, và hệ thống điền giá trị của thông báo vào đó, đã mã hóa cho URL.

| Biến môi trường | Dùng cho | Chỗ trống dùng được |
|---|---|---|
| `UI_LINK_MY_COURSES` | `PURCHASE_COMPLETED` | Không có |
| `UI_LINK_STUDENT_QUESTION` | `NEW_ANSWER` gửi học viên | `{course_slug}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_QUESTION` | `NEW_QUESTION`, và `NEW_ANSWER` gửi chủ khóa học | `{course_id}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_COURSE` | `COURSE_REVIEWED` | `{course_id}` |
| `UI_LINK_ADMIN_PAYMENTS` | `PAYMENT_ACTION_REQUIRED` | `{kind}` |

30. `data` và email không chứa email của người khác, số tài khoản hay nội dung chuyển khoản. Nội dung do người dùng nhập được hiện dạng chữ, không chạy HTML.

**Chuông thông báo**

31. Danh sách trả về thông báo của chính tài khoản đang đăng nhập, mới nhất trước. Tham số là `pageNum`, `pageSize` (mặc định 20, tối đa 50) và `unread` (mặc định false). `unread=true` chỉ trả về thông báo chưa đọc.
32. Đánh dấu một thông báo đã đọc nhiều lần vẫn thành công, và giữ thời điểm đọc đầu tiên. Thông báo của người khác, không tồn tại, hoặc chỉ gửi qua email trả về `notification_not_found`.
33. "Đánh dấu tất cả" chỉ ảnh hưởng đến thông báo của mình có tại lúc đó. Không có gì để đánh dấu vẫn thành công.
34. Trạng thái đã đọc không được đẩy realtime sang tab khác. Tab khác thấy khi tải lại.
35. Kết nối bị ngắt thì tin trong lúc đó không được gửi lại qua WebSocket. Client tải lại danh sách sau khi kết nối lại.
36. Người chưa đăng nhập nhận `unauthenticated` từ cả 4 API.

### C. Setting

37. Nhóm mới `NOTIFICATION` theo các quy tắc chung của spec 008 (quy tắc 008-1 đến 008-7). Nhóm này không có `enabled` chung.
38. Mỗi loại ở quy tắc 12 có hai công tắc `email` và `realtime`, mặc định đều bật.
39. Mỗi lần sửa phải gửi đủ 5 loại và cả hai công tắc. Thiếu hoặc null thì trả về `bad_request` và không lưu gì.
40. Setting được đọc lúc xử lý sự kiện. Bật lại một loại không gửi bù các sự kiện trước đó. Tắt không làm mất thông báo đã có ở chuông.
41. Tắt cả hai công tắc thì loại đó không tạo thông báo nào.

## Mã lỗi

Có 1 mã mới:

| Mã | `status` | `message` |
|---|---|---|
| `notification_not_found` | `"400"` | `Notification 57 not found` |

## Dữ liệu

Bảng mới `notification`:

| Cột | Nội dung |
|---|---|
| `student_id`, `user_id` | Người nhận. Luôn có đúng một trong hai |
| `type` | Loại ở quy tắc 12 |
| `event_key` | Tên của sự kiện, để không tạo trùng (quy tắc 21) |
| `data` | Nội dung ở quy tắc 26, tên trường `snake_case` |
| `in_app` | False khi `realtime` tắt. Dòng này không hiện ở chuông, chỉ dùng để không gửi trùng email |
| `read_at` | Null là chưa đọc |

Xóa một staff thì xóa cả thông báo của người đó.

**`docs/sql/add_notifications.sql`**, chạy trước khi deploy:

```sql
BEGIN;

CREATE TABLE IF NOT EXISTS public.notification (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    student_id bigint REFERENCES public.student (id),
    user_id bigint REFERENCES public."user" (id) ON DELETE CASCADE,
    type varchar(50) NOT NULL,
    event_key varchar(100) NOT NULL,
    data jsonb NOT NULL,
    in_app boolean NOT NULL,
    read_at timestamp(6),
    created_at timestamp(6),
    updated_at timestamp(6),
    CONSTRAINT notification_has_one_account CHECK ((student_id IS NULL) <> (user_id IS NULL)),
    CONSTRAINT uk_notification_student_event UNIQUE (student_id, event_key),
    CONSTRAINT uk_notification_user_event UNIQUE (user_id, event_key)
);
CREATE INDEX IF NOT EXISTS idx_notification_student ON public.notification (student_id, id);
CREATE INDEX IF NOT EXISTS idx_notification_user ON public.notification (user_id, id);

-- Hibernate creates this check with the groups that exist at that time, and does not update it for new ones.
ALTER TABLE public.setting DROP CONSTRAINT IF EXISTS setting_key_check;

COMMIT;
```

Mình đã chạy thử script hai lần trên PostgreSQL 16 với `elearning_data.sql` và bảng `setting` còn ràng buộc cũ. Sau đó lưu được nhóm `NOTIFICATION`, sự kiện trùng không tạo dòng thứ hai, và xóa staff thì xóa cả thông báo.

## Ví dụ

`PUT /api/v1/admin/settings/notifications`, và cũng là `data` của response:

```json
{
  "purchase_completed": { "email": true, "realtime": true },
  "new_question": { "email": true, "realtime": true },
  "new_answer": { "email": true, "realtime": true },
  "course_reviewed": { "email": true, "realtime": true },
  "payment_action_required": { "email": true, "realtime": false }
}
```

`GET /api/v1/notifications?unread=true`:

```json
{
  "status": "200",
  "message": "success",
  "data": {
    "page_number": 0,
    "page_size": 20,
    "total_pages": 1,
    "total_elements": 1,
    "content": [
      {
        "id": 57,
        "type": "NEW_ANSWER",
        "data": {
          "course_id": 12,
          "course_title": "Spring Boot",
          "course_slug": "spring-boot",
          "lecture_id": 40,
          "lecture_title": "Transactions",
          "question_id": 8,
          "question_title": "When does it roll back?",
          "actor_name": "Tran Thi B",
          "excerpt": "Only for unchecked exceptions by default."
        },
        "read": false,
        "created_at": "2027-01-15T10:30:00"
      }
    ]
  }
}
```

`GET /api/v1/notifications/unread-count` trả về `data` là `{ "count": 3 }`.

Tin ở `/user/queue/notifications` là một phần tử của `content` ở trên, không có lớp `status`, `message`, `data` bên ngoài.

## Ghi chú cho lúc lập kế hoạch

**Phần A**

- **Quy tắc 1:** trình duyệt không gửi được header riêng khi mở WebSocket, nên token nằm ở lệnh `CONNECT`, kiểm tra bằng `ChannelInterceptor` như [tài liệu của Spring](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/authentication-token-based.html). `/ws/**` và `/sockjs/**` vẫn để `permitAll`. Nên tách phần kiểm tra token trong `JWTAuthenticationFilter` ra để dùng chung.
- **Tên của người kết nối** (`Principal`) phải gồm loại tài khoản và id, ví dụ `STUDENT:5`. Nếu dùng email thì học viên và staff có chung email sẽ nhận thông báo của nhau.
- **Quy tắc 1, kết nối hai lần:** lệnh `CONNECT` thứ hai trên một kết nối đã đăng nhập trả về `unauthorized`. Nếu không, một người có thể nghe kênh bằng tài khoản A, kết nối lại bằng tài khoản B, rồi vẫn giữ các kênh của A sau khi A bị vô hiệu hóa.
- **Quy tắc 3:** một job chạy mỗi 30 giây, để trường hợp chậm nhất vẫn trong 1 phút. Job hỏi các phiên của kết nối đang mở bằng một truy vấn, rồi đóng kết nối của phiên không còn hoạt động. Truy vấn này không được cập nhật `last_seen_at`. `common` không được phụ thuộc vào `identity`, nên thêm hàm vào interface `TokenSessions`.
- **Quy tắc 3, đổi vai trò:** `UserServiceImpl.update` đã gọi `endAllOfStaff` khi đổi email, mật khẩu hoặc vô hiệu hóa. Chỉ cần thêm trường hợp vai trò thay đổi. Test `otherStaffUpdatesEndNoSession` trong `LoginSessionTest` đang kiểm tra quy tắc cũ, nên phần về vai trò phải đổi theo quy tắc mới.
- **Quy tắc 4:** quyền nghe một câu hỏi thuộc `discussion`, còn `WebSocketConfig` nằm ở `common`. Cần một interface trong `common` mà `discussion` implement, giống `TokenSessions`. `EnrollmentLookup.requireCourseAccess` đọc tài khoản từ `SecurityContextHolder`, mà interceptor không tự có. Phải đặt vào trước khi kiểm tra và xóa đi ngay sau đó.
- **Quy tắc 5:** simple broker [hỗ trợ kênh có ký tự đại diện](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/handle-simple-broker.html), nên phải so khớp với danh sách cho phép, không phải danh sách cấm.
- **Quy tắc 6:** client phải chờ `CONNECTED` rồi mới nghe kênh, như các thư viện STOMP vẫn làm. Nếu không, khi bị từ chối thì kết nối vẫn bị đóng, nhưng lệnh `ERROR` có thể bị mất.
- **Quy tắc 7:** chặn mọi lệnh `SEND` trong interceptor, và cả `MESSAGE`, vì Spring phát lệnh `MESSAGE` của client giống như `SEND`.
- **Giữ kết nối:** bật heartbeat của simple broker (cần `TaskScheduler`). Kết nối chờ thông báo thường im lặng lâu, nên dễ bị proxy đóng nếu không có heartbeat.

**Phần B**

- **Hướng phụ thuộc:** `notification` nghe event trong `api/` của `course`, `order`, `payment` và `discussion`. Không module nào phụ thuộc ngược lại. `discussion` chưa có `api/`.
- **Event chỉ nên chứa id, enum và số tiền, không chứa tiêu đề hay nội dung.** Cột `serialized_event` của Spring Modulith 2.2 không khai báo độ dài, nên Hibernate tạo thành `varchar(255)`. Event dài hơn sẽ làm hỏng chính việc đang lưu. `notification` tự đọc nội dung lúc xử lý. Nếu lúc đó câu hỏi hoặc câu trả lời đã bị xóa thì bỏ qua.
- **Hai bước:** listener thứ nhất lưu dòng `notification` bằng `insert ... on conflict do nothing`. Mỗi dòng mới phát một event riêng, không gộp id của nhiều admin vào một event vì giới hạn 255 ký tự ở trên. Sau đó hai listener khác lo đẩy realtime và gửi email. Tất cả các listener này dùng `Propagation.NOT_SUPPORTED` như `VerificationCodeRequestedEventListener`. Listener có transaction giữ một kết nối database trong khi cần thêm một kết nối nữa để đánh dấu event đã xong, nên một event cho nhiều admin sẽ dùng hết connection pool.
- **Không gửi email ngay trong listener của `OrderCompletedEvent`.** `PurchaseEventRetry` chạy lại mọi listener lỗi của event này, tối đa 10 lần, nên email lỗi sẽ bị gửi lại, trái với quy tắc 24.
- **`event_key`:** `order:{id}`, `question:{id}`, `student-answer:{id}`, `user-answer:{id}`, `refund:{payment_id}`, `transaction:{id}:{reason}`. Duyệt khóa và mở lại kiểm tra có thể xảy ra nhiều lần với cùng một id, nên event cần một UUID riêng. Khóa của giao dịch phải có `reason`: một giao dịch `NO_CODE` được admin gán cho đơn sai số tiền sẽ thành `MISMATCHED`, rồi quay lại `UNMATCHED` với `ALREADY_PAID` khi đơn được trả bằng khoản khác. Nếu chỉ dùng `transaction:{id}` thì mất thông báo thứ hai.
- **Quy tắc 12:** `OrderCompletedEvent` có `course_ids` rỗng khi học viên đã có mọi khóa trong đơn. Trường hợp này chỉ có thông báo `REFUND` cho admin.
- **Quy tắc 15:** `PaymentReviewEvent` cũng được phát khi admin đóng kiểm tra, nên không dùng được cho thông báo. Cần event mới, phát ở `recordRefund`, `PaymentOutcome.startReview`, và **mọi** chỗ chuyển giao dịch sang `UNMATCHED`: `leaveToAdmin`, `saveDoublePayment`, và `settleMismatched` khi được gọi từ `PaymentOutcome.complete`. `settleMismatched` chỉ trả về số dòng đã sửa, nên phải lấy id của các giao dịch để tạo thông báo cho từng giao dịch. `recordRefund` chạy lại cho cùng một đơn không được tạo thông báo thứ hai.
- **Tên khóa có thể chứa ký tự xuống dòng.** Bỏ chúng trước khi đưa vào tiêu đề email. Trong template, dùng `th:text`, không dùng `th:utext`.

- **Quy tắc 29:** khai báo trong `application.yml`, dưới `ui`, cạnh `forgot-password`. Tên chỗ trống dùng `{...}`, không có `$`, để Spring không hiểu nhầm là biến của nó. Khi điền phải mã hóa giá trị cho URL, vì slug của các khóa cũ có thể chứa chữ có dấu và dấu ngoặc:

```yaml
ui:
  links:
    my-courses: ${UI_LINK_MY_COURSES:${ui.url}}
    student-question: ${UI_LINK_STUDENT_QUESTION:${ui.url}}
    instructor-question: ${UI_LINK_INSTRUCTOR_QUESTION:${ui.url}}
    instructor-course: ${UI_LINK_INSTRUCTOR_COURSE:${ui.url}}
    admin-payments: ${UI_LINK_ADMIN_PAYMENTS:${ui.url}}
```

**Phần C**

- Thêm `NOTIFICATION` vào `SettingGroup` và dùng `SettingStore` như `RevenueShareService`. Record và controller nằm ở `notification`. Dùng `Boolean` với `@NotNull`, và `@Valid` cho từng loại.
- Test với database mới không phát hiện được ràng buộc `setting_key_check` cũ, như spec 013 đã ghi.

## Hoàn thành khi

### A. Bảo mật WebSocket

- [x] Kết nối không có token, token sai, token hết hạn, token của phiên đã kết thúc và của tài khoản bị vô hiệu hóa đều bị từ chối với đúng mã, ở cả `/ws` và `/sockjs/ws`.
- [x] Học viên đã ghi danh, chủ khóa học và admin nghe được câu hỏi. Học viên chưa ghi danh, instructor khác và học viên có cùng email với chủ khóa học thì không.
- [x] `/topic/questions/*`, `/topic/**` và kênh lạ bị từ chối.
- [x] Gửi tin vào `/app/chat/1` và `/topic/questions/1` bị từ chối, và người đang nghe không nhận được gì.
- [x] Câu trả lời của học viên và của staff đến được người đang nghe mà client không phải gửi lại. Tin không có email.
- [x] Lưu câu trả lời thất bại thì không có tin nào.
- [x] Đăng xuất thì kết nối của phiên đó bị đóng trong 1 phút. Kết nối của phiên khác vẫn mở.
- [x] Admin đổi vai trò của một staff: token cũ trả về `invalid_token`, và kết nối bị đóng trong 1 phút. Cập nhật tên mà giữ nguyên vai trò thì phiên vẫn còn.

### B. Thông báo

- [x] Mỗi loại ở quy tắc 12 tạo đúng thông báo cho đúng người, cả email và trong app.
- [x] Đơn 0đ có thông báo. Đơn chỉ gồm khóa đã có không báo mua thành công, và admin nhận `REFUND`.
- [x] Ba trường hợp ở quy tắc 13 đúng. Người tự trả lời câu hỏi của mình không nhận thông báo.
- [x] Duyệt, từ chối và gỡ khóa có đúng `result` và lý do. Duyệt lại khóa đang bán và instructor tự gỡ khóa không có thông báo.
- [x] Mỗi chỗ chuyển giao dịch sang `UNMATCHED` tạo một thông báo cho mỗi admin đang hoạt động. Admin đóng kiểm tra không tạo thông báo.
- [x] Giao dịch `NO_CODE` được gán cho một đơn sai số tiền, sau đó đơn được trả bằng khoản khác: mỗi admin có hai thông báo `TRANSACTION` cho giao dịch đó.
- [x] Học viên và staff có cùng email, hoặc cùng id, không nhận thông báo của nhau, ở cả API và realtime.
- [x] Tài khoản bị vô hiệu hóa không nhận email và không có dòng mới.
- [x] Mail server lỗi: câu hỏi vẫn được lưu, thông báo vẫn hiện trong app, và email không được gửi lại.
- [x] Người không mở web lúc đó vẫn thấy thông báo khi tải danh sách. Người mở 2 tab nhận ở cả 2 tab.
- [x] Đổi tên khóa hoặc xóa câu hỏi không làm đổi thông báo cũ.
- [x] Tên khóa có `<script>` và ký tự xuống dòng hiện đúng dạng chữ trong email, và email vẫn gửi được.
- [x] Khi chưa đặt biến nào, nút trong cả 5 loại email mở `ui.url`. Đặt `UI_LINK_STUDENT_QUESTION` thành `https://example.com/learn/{course_slug}?question={question_id}` thì email có đúng slug và id. Slug có dấu tiếng Việt vẫn tạo ra link mở được.
- [x] Danh sách, `unread`, số chưa đọc và phân trang đúng. `pageSize` 51 trả về lỗi như các API phân trang khác.
- [x] Đọc thông báo của người khác trả về `notification_not_found` và không thay đổi gì. Đọc hai lần giữ thời điểm đầu.

### C. Setting

- [x] Chưa lưu lần nào thì API trả về 10 công tắc đều bật.
- [x] Mỗi tổ hợp của `email` và `realtime` cho đúng kết quả ở quy tắc 22, 23 và 41.
- [x] Thiếu một loại hoặc một công tắc, hoặc giá trị null, trả về `bad_request` và không lưu gì.
- [x] Học viên và instructor nhận `unauthorized`, người chưa đăng nhập nhận `unauthenticated`.
- [x] Tắt mọi công tắc thì 4 loại email tài khoản vẫn được gửi.

### Chung

- [x] Xử lý cùng một sự kiện hai lần, kể cả cùng lúc, chỉ tạo một thông báo và một email cho mỗi người (kiểm tra trên PostgreSQL).
- [x] Hai request cùng lúc đánh dấu đã đọc đều thành công.
- [x] Xóa một staff có thông báo không bị lỗi.
- [x] Script chạy hai lần không lỗi trên database cũ. Sau đó lưu được setting mới.
- [ ] `.\mvnw.cmd test` chạy thành công, gồm cả `ModulithStructureTest`.

## Ảnh hưởng đến phần đang có

- **Phần A không làm hỏng website hiện tại,** vì `elearning_ui` chưa có code WebSocket. Client khác đang nghe Q&A realtime sẽ không kết nối được cho đến khi gửi token lúc kết nối. Tạo và xem câu trả lời qua REST vẫn như cũ.
- **Staff bị đổi vai trò phải đăng nhập lại.** Trước đây vai trò mới có hiệu lực ngay mà không cần đăng nhập lại.
- **Phần B và C không làm hỏng client hiện tại,** vì chỉ thêm API mới. Email chạy ngay sau khi deploy. Chuông và realtime chỉ thấy được khi client dùng các API đó.

## Câu hỏi đã chốt

thuan duyệt spec với cả 5 đề xuất đầu. Câu 6 đến 8 phát sinh khi đối chiếu spec với code, và được chốt ngày 2026-12-27.

1. **Làm 5 loại ở quy tắc 12, mỗi loại có công tắc email và realtime riêng, mặc định bật hết?** Có. Khóa đang bán bị admin gỡ cũng nằm trong loại `COURSE_REVIEWED`.
2. **Tắt `realtime` thì thông báo có còn hiện ở chuông không?** Không (quy tắc 22).
3. **Ai nhận "Có trả lời mới"?** Người đặt câu hỏi. Khi chính người đó viết tiếp thì chủ khóa học nhận (quy tắc 13).
4. **Email viết bằng tiếng gì?** Tiếng Anh, giống 4 email đang có.
5. **Email gửi lỗi có gửi lại không?** Không, vì đã có thông báo trong app.
6. **Đổi vai trò của staff có kết thúc phiên đăng nhập không?** Có (quy tắc 3). Nếu không, một kết nối đang mở có thể giữ quyền admin cũ đến 15 ngày.
7. **Lưu thông báo bị lỗi thì có thử lại không?** Không, trừ `PURCHASE_COMPLETED` vì job đang có đã chạy lại event của nó. Rủi ro được ghi ở dưới.
8. **Chia thành mấy pull request?** Hai: phần A, sau đó phần B và C.

## Rủi ro đã biết, chưa xử lý

- **Hết lượt gửi email trong ngày.** App đang gửi qua `smtp.gmail.com`. Gmail cá nhân giới hạn khoảng [500 email mỗi ngày](https://support.google.com/mail/answer/22839?hl=en), Google Workspace trả phí là [2.000](https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace). Thông báo dùng chung lượt với mã xác thực, nên hết lượt thì **người mới không đăng ký được** trong tối đa 24 giờ. Khi số email tăng, admin nên tắt email của `NEW_QUESTION` và `NEW_ANSWER`, hoặc chuyển sang dịch vụ gửi email riêng.
- **Một học viên có thể làm instructor nhận rất nhiều email,** vì chưa giới hạn số câu hỏi. Nên làm cùng spec Q&A.
- **Chỉ chạy được với một instance backend.** Broker nằm trong bộ nhớ, nên người dùng ở instance này không nhận tin từ instance kia. Chuông và email vẫn đúng.
- **API Q&A vẫn trả về email** của người hỏi và người trả lời cho mọi người trong khóa. Spec này chỉ bỏ email khỏi tin realtime.
- **Admin khác đã xử lý xong khoản tiền** thì thông báo của các admin còn lại vẫn chưa đọc.
- **Giao dịch SePay quá hạn xử lý** (`PROCESSING_FAILED`) không có thông báo, vì chỉ được tính khi admin mở danh sách.
- **Nội dung đã bị xóa** thì thông báo cũ vẫn chứa id của nội dung đó.
- **Bảng `notification` tăng mãi,** vì chưa xóa thông báo cũ.
- **App dừng đột ngột** đúng lúc gửi thì email đó có thể mất.
- **Lưu thông báo bị lỗi,** hoặc app dừng trước khi lưu xong, thì thông báo đó mất ở cả chuông và email. Riêng `PURCHASE_COMPLETED` được chạy lại. Câu hỏi, câu trả lời, trạng thái khóa học và danh sách khoản tiền vẫn đúng.
- **Đơn chỉ gồm khóa đã có** có thể báo mua thành công nhầm, nếu app dừng ngay sau khi xử lý đơn. Khi đó `PaymentCompletedEvent` được chạy lại, và `OrderCompletedEvent` lần hai chứa mọi khóa trong đơn.
