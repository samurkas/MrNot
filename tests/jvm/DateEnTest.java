package app.katman.notes;
import java.time.*;
/** tests/en-tarih.txt: her satırın günü, saati, tekrarı ve kalan adı aynen tutmalı. */
public final class DateEnTest{public static void main(String[] a) throws Exception{LocalDateTime now=LocalDateTime.parse("2027-01-06T21:00");Dil.monthFirst=true;int bad=0,n=0;
for(String l:java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getProperty("sesplan"),"../en-tarih.txt"))){if(l.isBlank()||l.startsWith("#"))continue;String[] p=l.split(" => ");SmartDate.When w=DateEn.read(p[0],now,"");String g=(w.day.isEmpty()?"-":w.day.startsWith("2027-")?w.day.substring(5):w.day)+"|"+w.time+"|"+w.repeat+"|"+w.rest;n++;if(!g.equals(p[1])){bad++;System.out.println("XX "+p[0]+"\n   beklenen "+p[1]+"\n   çıkan    "+g);}}
System.out.println((bad==0?"GEÇTİ: ":"KALDI: ")+(n-bad)+"/"+n);if(bad>0)throw new AssertionError();}}
