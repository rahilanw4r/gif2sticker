package com.n4no.webpencoder.webp.muxer.stream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
public class FileSeekableOutputStream implements SeekableOutputStream {
 private final FileOutputStream output;
 public FileSeekableOutputStream(File file) throws FileNotFoundException { output=new FileOutputStream(file); }
 @Override public void setPosition(int position) throws IOException { output.getChannel().position(position); }
 @Override public void write(byte[] bytes,int length) throws IOException { output.write(bytes,0,length); }
 @Override public void close() throws IOException { output.close(); }
}