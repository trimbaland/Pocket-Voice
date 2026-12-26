package com.ollie.pocket;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
public class AudioStoreTest {
 static int pass=0,fail=0;
 static void check(String id,boolean ok,String context){System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+context);if(ok)pass++;else fail++;}
 static boolean rejects(RunnableIo r){try{r.run();return false;}catch(IOException|IllegalArgumentException e){return true;}}
 interface RunnableIo {void run()throws IOException;}
 public static void main(String[] args)throws Exception{
  System.out.println("id\tresult\tcase");
  File dir=Files.createTempDirectory("pocket-audio").toFile();AudioStore store=new AudioStore(dir);
  byte[] sound=new byte[3200];new Random(82).nextBytes(sound);
  AudioStore.Draft d=store.begin();d.append(sound,sound.length);
  check("A01",store.list().isEmpty(),"Active recording is not prematurely published");
  AudioStore.Clip clip=d.finish();check("A02",clip!=null&&clip.bytes()==sound.length&&Arrays.equals(sound,Files.readAllBytes(clip.file().toPath())),"Stop publishes exact PCM");
  check("A03",store.list().size()==1,"Saved clip survives fresh store instance");
  String crash=UUID.randomUUID().toString();Files.write(new File(dir,crash+".part").toPath(),sound);check("A04",new AudioStore(dir).list().size()==2&&store.get(crash)!=null,"Process-death orphan draft recovered");
  String odd=UUID.randomUUID().toString();Files.write(new File(dir,odd+".part").toPath(),Arrays.copyOf(sound,101));store.list();check("A05",store.get(odd).bytes()==100,"Partial PCM sample truncated only to sample boundary");
  String empty=UUID.randomUUID().toString();Files.write(new File(dir,empty+".part").toPath(),new byte[0]);store.list();check("A06",store.get(empty)==null,"Empty interrupted capture not represented as a successful note");
  AudioStore.Draft max=store.begin();byte[] big=new byte[AudioStore.MAX_BYTES];max.append(big,big.length);check("A07",max.append(sound,sound.length)==0&&max.finish().bytes()==AudioStore.MAX_BYTES,"Two-minute cap enforced even if microphone continues");
  ByteArrayOutputStream out=new ByteArrayOutputStream();AudioStore.wav(clip,out);byte[] wav=out.toByteArray();ByteBuffer h=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
  check("A08",wav.length==sound.length+44&&h.getInt(4)==sound.length+36&&h.getInt(24)==16000&&h.getShort(34)==16&&h.getInt(40)==sound.length&&Arrays.equals(Arrays.copyOfRange(wav,44,wav.length),sound),"WAV header and exact audio");
  String sha=AudioStore.hash(clip);AudioStore receiver=new AudioStore(Files.createTempDirectory("pocket-receiver").toFile());
  check("A09",receiver.receive(clip.id(),clip.bytes(),sha,new ByteArrayInputStream(sound)).bytes()==clip.bytes(),"Verified receiver persists matching bytes");
  receiver.receive(clip.id(),clip.bytes(),sha,new ByteArrayInputStream(sound));check("A10",receiver.list().size()==1,"Duplicate audio delivery idempotent");
  check("A11",rejects(()->receiver.receive(UUID.randomUUID().toString(),sound.length,sha,new ByteArrayInputStream(Arrays.copyOf(sound,100))))&&receiver.list().size()==1,"Truncated transfer cannot publish");
  byte[] other=sound.clone();other[0]^=1;check("A12",rejects(()->receiver.receive(UUID.randomUUID().toString(),sound.length,sha,new ByteArrayInputStream(other))),"Checksum mismatch cannot publish");
  String otherHash=AudioStore.hex(AudioStore.digest().digest(other));check("A13",rejects(()->receiver.receive(clip.id(),sound.length,otherHash,new ByteArrayInputStream(other)))&&AudioStore.hash(receiver.get(clip.id())).equals(sha),"Conflicting UUID cannot replace recording");
  check("A14",rejects(()->receiver.receive("../outside",sound.length,sha,new ByteArrayInputStream(sound))),"Path traversal ID rejected");
  check("A15",rejects(()->receiver.receive(UUID.randomUUID().toString(),AudioStore.MAX_BYTES+2L,sha,new ByteArrayInputStream(sound))),"Oversize envelope rejected first");
  check("A16",rejects(()->receiver.receive(UUID.randomUUID().toString(),sound.length,sha,new ByteArrayInputStream(Arrays.copyOf(sound,sound.length+2)))),"Trailing bytes rejected");
  String bad=UUID.randomUUID().toString();File broken=new File(dir,bad+".pcm");Files.write(broken.toPath(),new byte[]{1});AudioStore.Scan scan=store.scan();check("A17",scan.damaged()==1&&scan.clips().size()==4&&broken.exists(),"Bad clip visible and retained; other clips accessible");
  receiver.delete(clip.id());check("A18",receiver.list().isEmpty(),"Explicit local deletion removes just requested audio");
  System.err.println("Audio store: "+pass+" pass / "+fail+" fail");if(fail!=0)System.exit(1);
 }
}
