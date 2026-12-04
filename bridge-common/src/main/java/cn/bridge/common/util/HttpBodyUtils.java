package cn.bridge.common.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.ErrorCode;

public final class HttpBodyUtils {

    private static final int COPY_BUFFER_BYTES = 8192;

    private HttpBodyUtils() {
    }

    public static byte[] readLimited(InputStream input, long limit, ErrorCode overflowErrorCode) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        int count;
        while ((count = input.read(buffer)) != -1) {
            Asserts.isTrue(count <= limit - output.size(), overflowErrorCode);
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }
}