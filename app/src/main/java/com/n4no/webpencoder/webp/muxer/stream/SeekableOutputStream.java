package com.n4no.webpencoder.webp.muxer.stream;
import java.io.IOException;
public interface SeekableOutputStream {
 void setPosition(int position) throws IOException;
 void write(byte[] bytes,int length) throws IOException;
 void close() throws IOException;
}