package org.karma.work;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

/** Private workspace, bounded text writes, no execution of generated code. */
public final class Workspace {
 private final Path root;
 public Workspace(File privateDir)throws IOException{
   root=privateDir.toPath().resolve("missions").toAbsolutePath().normalize();
   Files.createDirectories(root);
   if(Files.isSymbolicLink(root))throw new IOException("Invalid root");
 }
 private Path resolve(String name)throws IOException{
   if(name==null||!name.matches("[A-Za-z0-9_-]{1,64}\\.(txt|md|json|java|py|js)"))throw new IOException("Invalid filename");
   Path p=root.resolve(name);
   if(Files.isSymbolicLink(p))throw new IOException("Symbolic link forbidden");
   return p;
 }
 public synchronized File create(String name,String text)throws IOException{
   if(text==null||text.length()>65536)throw new IOException("Text limit");
   byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
   if(bytes.length>262144)throw new IOException("Byte limit");
   Path target=resolve(name);
   try(java.util.stream.Stream<Path> files=Files.list(root)){if(files.limit(128).count()>=128)throw new IOException("Workspace full");}
   Files.write(target,bytes,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
   return target.toFile();
 }
 public synchronized String read(String name)throws IOException{
   Path p=resolve(name);
   if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>262144)throw new IOException("Invalid file");
   return new String(Files.readAllBytes(p),StandardCharsets.UTF_8);
 }
}
