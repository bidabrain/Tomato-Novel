package com.thl.book.fanqie;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 假的番茄服务器：按地址里的一段文字回应，记下每个请求。 */
final class FakeSite implements FanqieWeb.Transport {

    static final class Request {
        String url, body;
        Map<String, String> headers;
    }

    final List<Request> requests = new ArrayList<>();
    private final Map<String, List<FanqieWeb.Reply>> replies = new HashMap<>();

    /** 同一段地址多次 on：依次回应，最后一个一直用。 */
    FanqieWeb.Reply on(String part, String body) {
        FanqieWeb.Reply r = new FanqieWeb.Reply();
        r.body = body;
        if (!replies.containsKey(part)) replies.put(part, new ArrayList<>());
        replies.get(part).add(r);
        return r;
    }

    void clear(String part) {
        replies.remove(part);
    }

    int count(String part) {
        int n = 0;
        for (Request r : requests) if (r.url.contains(part)) n++;
        return n;
    }

    String lastBody(String part) {
        for (int i = requests.size() - 1; i >= 0; i--)
            if (requests.get(i).url.contains(part)) return requests.get(i).body;
        return null;
    }

    @Override
    public FanqieWeb.Reply send(String url, Map<String, String> headers, String jsonBody) throws IOException {
        Request q = new Request();
        q.url = url;
        q.headers = headers;
        q.body = jsonBody;
        requests.add(q);
        for (Map.Entry<String, List<FanqieWeb.Reply>> e : replies.entrySet()) {
            if (!url.contains(e.getKey())) continue;
            return e.getValue().size() > 1 ? e.getValue().remove(0) : e.getValue().get(0);
        }
        throw new IOException("no reply");
    }
}
