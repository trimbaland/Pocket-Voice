import com.ollie.pocket.whisper.WhisperEngine;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Usage: model file, then raw 16 kHz PCM16 files. One tab-separated line each: name, ms, confidence, text. */
public class WhisperBench {
 public static void main(String[] a)throws Exception{
  PrintStream out=new PrintStream(System.out,true,StandardCharsets.UTF_8);
  for(int i=1;i<a.length;i++){
   byte[] b=Files.readAllBytes(Path.of(a[i]));short[] pcm=new short[b.length/2];ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
   long t=System.nanoTime();var r=WhisperEngine.transcribe(new File(a[0]),pcm,"en",()->false);
   out.println(Path.of(a[i]).getFileName()+"\t"+(System.nanoTime()-t)/1000000+"\t"+r.confidence()+"\t"+r.text());
  }
 }
}
