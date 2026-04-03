package webserver;

import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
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

            // 헤더 정보 끝까지 읽기 (지금 당장 쓰진 않지만 입력 스트림을 비워주기 위함)
            while (!line.equals("")) {
                line = br.readLine();
            }

            // 3. "/" 요청이 오면 "/index.html"로 매핑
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

    private void responseBody(DataOutputStream dos, byte[] body) {
        try {
            dos.write(body, 0, body.length);
            dos.flush();
        } catch (IOException e) {
            log.log(Level.SEVERE, e.getMessage());
        }
    }

}