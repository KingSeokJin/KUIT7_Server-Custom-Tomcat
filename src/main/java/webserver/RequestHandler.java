package webserver;

import db.MemoryUserRepository;
import http.util.HttpRequestUtils;
import http.util.IOUtils;
import model.User;

import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class RequestHandler implements Runnable{
    Socket connection;
    private static final Logger log = Logger.getLogger(RequestHandler.class.getName());

    public RequestHandler(Socket connection) {
        this.connection = connection;
    }

    @Override
    public void run() {
        log.log(Level.INFO, "New Client Connect! Connected IP : " + connection.getInetAddress() + ", Port : " + connection.getPort());
        try (InputStream in = connection.getInputStream(); OutputStream out = connection.getOutputStream()){
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            DataOutputStream dos = new DataOutputStream(out);

            // 1. HTTP Request의 Start Line 읽기
            String line = br.readLine();
            if (line == null) {
                return;
            }

            log.log(Level.INFO, "Request Line: " + line);

            // 2. Start Line에서 HTTP 메서드와 URL 분리 (예: "GET /index.html HTTP/1.1")
            String[] tokens = line.split(" ");
            String method = tokens[0];
            String url = tokens[1];

            // 1. 헤더를 한 줄씩 읽으면서 Content-Length 값을 찾아내기.
            int contentLength = 0;
            boolean isLogined = false;
            while (!line.equals("")) {
                line = br.readLine();
                if (line.startsWith("Content-Length")) {
                    contentLength = Integer.parseInt(line.split(": ")[1]);
                }
                if (line.startsWith("Cookie") && line.contains("logined=true")) {
                    isLogined = true;
                }
            }

            // 2. POST 방식의 회원가입 요청이 들어왔을 때의 처리 (요구사항 3, 4)
            if (method.equals("POST") && url.equals("/user/signup")) {
                // IOUtils를 사용해 바디에 숨겨진 데이터를 읽어옴.
                String body = IOUtils.readData(br, contentLength);

                // 읽어온 "userId=...&password=..." 형태의 문자열을 Map으로 예쁘게 쪼갬.
                Map<String, String> params = HttpRequestUtils.parseQueryParameter(body);

                // Map에 담긴 정보로 새로운 User 객체를 생성하고 저장소에 저장합니다.
                User user = new User(
                        params.get("userId"),
                        params.get("password"),
                        params.get("name"),
                        params.get("email")
                );
                MemoryUserRepository.getInstance().addUser(user);
                log.log(Level.INFO, "새로운 유저 가입 완료! 이름: " + user.getName());

                // 3. 저장이 완료되면 클라이언트를 메인 화면으로 Redirect.
                response302Header(dos, "/index.html");
                return; // 여기서 return을 해야 아래의 파일 읽는 로직으로 넘어가지 않음
            }

            // 로그인 로직 (요구사항 5)
            if (method.equals("POST") && url.equals("/user/login")) {
                String body = IOUtils.readData(br, contentLength);
                Map<String, String> params = HttpRequestUtils.parseQueryParameter(body);

                // 저장소에서 유저 찾기
                User user = MemoryUserRepository.getInstance().findUserById(params.get("userId"));

                // 유저가 존재하고 비밀번호가 일치하면 로그인 성공
                if (user != null && user.getPassword().equals(params.get("password"))) {
                    log.log(Level.INFO, "로그인 성공! 유저: " + user.getName());
                    // 로그인 성공 시 브라우저에게 쿠키(logined=true)를 발급하며 메인으로 리다이렉.
                    response302HeaderWithCookie(dos, "/index.html", "logined=true");
                } else {
                    log.log(Level.INFO, "로그인 실패!");
                    // 실패 시 로그인 실패 화면으로 튕겨냅니다.
                    response302Header(dos, "/user/login_failed.html");
                }
                return;
            }

            // User List 접근 권한 확인 로직 (요구사항 6)
            if (url.equals("/user/userList")) {
                if (isLogined) {
                    // 쿠키가 있으면 파일 경로를 /user/list.html로 바꿔서 아래 파일 읽기로 넘깁니다.
                    url = "/user/list.html";
                } else {
                    // 쿠키가 없으면 로그인 페이지로 쫓아냅니다.
                    response302Header(dos, "/user/login.html");
                    return;
                }
            }

            if (url.equals("/")) {
                url = "/index.html";
            }

            // 4. webapp 폴더에서 요청한 파일 읽어오기
            byte[] body = Files.readAllBytes(new File("./KUIT7_Server-Custom-Tomcat/webapp" + url).toPath());
            // 5. 요청 URL 확장자에 따라 Content-Type 설정 (요구사항 7)
            String contentType = "text/html;charset=utf-8";
            if (url.endsWith(".css")) {
                contentType = "text/css;charset=utf-8";
            } else if (url.endsWith(".js")) {
                contentType = "application/javascript;charset=utf-8";
            }
            // 6. 헤더 및 바디 응답 전송
            response200Header(dos, body.length, contentType);
            responseBody(dos, body);

        } catch (IOException e) {
            log.log(Level.SEVERE,e.getMessage());
        }
    }

    private void response200Header(DataOutputStream dos, int lengthOfBodyContent, String contentType) {
        try {
            dos.writeBytes("HTTP/1.1 200 OK \r\n");
            dos.writeBytes("Content-Type: " + contentType + "\r\n");
            dos.writeBytes("Content-Length: " + lengthOfBodyContent + "\r\n");
            dos.writeBytes("\r\n");
        } catch (IOException e) {
            log.log(Level.SEVERE, e.getMessage());
        }
    }

    // 4. 요구사항 4: 302 Redirect 상태 코드와 Location 헤더를 쏘는 메서드
    private void response302Header(DataOutputStream dos, String location) {
        try {
            dos.writeBytes("HTTP/1.1 302 Found \r\n"); // 302 Found: 주소가 임시로 변경됨!
            dos.writeBytes("Location: " + location + "\r\n"); // Location: 이쪽으로 다시 요청해봐!
            dos.writeBytes("\r\n");
        } catch (IOException e) {
            log.log(Level.SEVERE, e.getMessage());
        }
    }

    // 쿠키를 세팅하는 302 Redirect 메서드 추가
    private void response302HeaderWithCookie(DataOutputStream dos, String location, String cookie) {
        try {
            dos.writeBytes("HTTP/1.1 302 Found \r\n");
            dos.writeBytes("Location: " + location + "\r\n");
            dos.writeBytes("Set-Cookie: " + cookie + "; Path=/\r\n"); // 쿠키 발급
            dos.writeBytes("\r\n");
        } catch (IOException e) {
            log.log(Level.SEVERE, e.getMessage());
        }
    }

    private void responseBody(DataOutputStream dos, byte[] body) {
        try {
            dos.write(body, 0, body.length);
            dos.flush();
        } catch (IOException e) {
            log.log(Level.SEVERE, e.getMessage());
        }
    }

}