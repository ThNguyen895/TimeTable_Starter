<?php
header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *'); // Chỉ phù hợp môi trường học tập/local; production cần giới hạn origin.
header('Access-Control-Allow-Headers: Content-Type, Authorization');
header('Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS');
if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') { http_response_code(204); exit; }
require_once __DIR__ . '/config.php';

function respond(int $status, array $data): void {
    http_response_code($status);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function input(): array {
    $raw = file_get_contents('php://input');
    $data = json_decode($raw ?: '{}', true);
    return is_array($data) ? $data : [];
}
function bearerToken(): string {
    $header = $_SERVER['HTTP_AUTHORIZATION'] ?? '';
    if (!$header && function_exists('getallheaders')) {
        $headers = getallheaders(); $header = $headers['Authorization'] ?? $headers['authorization'] ?? '';
    }
    return preg_match('/Bearer\s+(.+)/i', $header, $m) ? trim($m[1]) : '';
}
function requireUser(): int {
    $token = bearerToken();
    if ($token === '') respond(401, ['success' => false, 'message' => 'Vui lòng đăng nhập.']);
    $stmt = db()->prepare('SELECT user_id FROM api_tokens WHERE token_hash = ? AND expires_at > NOW()');
    $stmt->execute([hash('sha256', $token)]);
    $row = $stmt->fetch();
    if (!$row) respond(401, ['success' => false, 'message' => 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.']);
    return (int)$row['user_id'];
}
function issueToken(int $userId): string {
    $token = bin2hex(random_bytes(32));
    $stmt = db()->prepare('INSERT INTO api_tokens(user_id, token_hash, expires_at) VALUES(?,?,DATE_ADD(NOW(), INTERVAL 30 DAY))');
    $stmt->execute([$userId, hash('sha256', $token)]);
    return $token;
}

try {
    $route = $_GET['route'] ?? '';
    $method = $_SERVER['REQUEST_METHOD'];
    $data = input();

    if ($route === 'register' && $method === 'POST') {
        $name = trim($data['full_name'] ?? ''); $email = strtolower(trim($data['email'] ?? '')); $password = $data['password'] ?? '';
        if ($name === '' || !filter_var($email, FILTER_VALIDATE_EMAIL) || strlen($password) < 6)
            respond(422, ['success' => false, 'message' => 'Tên, email hợp lệ và mật khẩu tối thiểu 6 ký tự là bắt buộc.']);
        $stmt = db()->prepare('INSERT INTO users(full_name,email,password_hash) VALUES(?,?,?)');
        try { $stmt->execute([$name, $email, password_hash($password, PASSWORD_DEFAULT)]); }
        catch (PDOException $e) { if ($e->getCode() === '23000') respond(409, ['success' => false, 'message' => 'Email đã được sử dụng.']); throw $e; }
        $id = (int)db()->lastInsertId();
        respond(201, ['success' => true, 'message' => 'Đăng ký thành công.', 'token' => issueToken($id)]);
    }

    if ($route === 'login' && $method === 'POST') {
        $email = strtolower(trim($data['email'] ?? '')); $password = $data['password'] ?? '';
        $stmt = db()->prepare('SELECT id,password_hash FROM users WHERE email=?'); $stmt->execute([$email]); $user = $stmt->fetch();
        if (!$user || !password_verify($password, $user['password_hash'])) respond(401, ['success' => false, 'message' => 'Email hoặc mật khẩu không đúng.']);
        respond(200, ['success' => true, 'message' => 'Đăng nhập thành công.', 'token' => issueToken((int)$user['id'])]);
    }

    if ($route === 'schedules') {
        $userId = requireUser();
        if ($method === 'GET') {
            $stmt = db()->prepare('SELECT id,subject_name,day_of_week,start_time,end_time,room,class_name FROM schedules WHERE user_id=? ORDER BY day_of_week,start_time');
            $stmt->execute([$userId]);
            respond(200, ['success' => true, 'schedules' => $stmt->fetchAll()]);
        }
        if ($method === 'POST') {
            $subject = trim($data['subject_name'] ?? ''); $day = (int)($data['day_of_week'] ?? 0);
            $start = $data['start_time'] ?? ''; $end = $data['end_time'] ?? '';
            if ($subject === '' || $day < 1 || $day > 7 || !preg_match('/^([01]\d|2[0-3]):[0-5]\d$/', $start) || !preg_match('/^([01]\d|2[0-3]):[0-5]\d$/', $end) || $start >= $end)
                respond(422, ['success' => false, 'message' => 'Dữ liệu không hợp lệ. Kiểm tra tên môn, thứ và giờ HH:mm (giờ kết thúc phải sau giờ bắt đầu).']);
            $stmt = db()->prepare('INSERT INTO schedules(user_id,subject_name,day_of_week,start_time,end_time,room,class_name) VALUES(?,?,?,?,?,?,?)');
            $stmt->execute([$userId, $subject, $day, $start, $end, trim($data['room'] ?? ''), trim($data['class_name'] ?? '')]);
            respond(201, ['success' => true, 'message' => 'Đã thêm lịch học.', 'id' => (int)db()->lastInsertId()]);
        }
        if ($method === 'DELETE') {
            $id = (int)($data['id'] ?? 0);
            $stmt = db()->prepare('DELETE FROM schedules WHERE id=? AND user_id=?'); $stmt->execute([$id, $userId]);
            if ($stmt->rowCount() === 0) respond(404, ['success' => false, 'message' => 'Không tìm thấy lịch học.']);
            respond(200, ['success' => true, 'message' => 'Đã xóa lịch học.']);
        }
    }
    respond(404, ['success' => false, 'message' => 'Không tìm thấy API hoặc phương thức không được hỗ trợ.']);
} catch (Throwable $e) {
    // Không trả thông tin nhạy cảm của database về ứng dụng.
    error_log($e->getMessage());
    respond(500, ['success' => false, 'message' => 'Lỗi máy chủ. Kiểm tra cấu hình PHP/MySQL và log Apache.']);
}
