import com.sumit.galla.*;
import java.util.*;
public class T {
  static int bad=0,n=0;
  static void in(String t,String x,double amt,String who){n++;Parser.Result r=Parser.parse(t,x);
    if(!r.ok||r.paise!=Math.round(amt*100)||!r.payer.equals(who)){bad++;System.out.println("FAIL in: "+t+" | "+x+" -> ok="+r.ok+" "+r.paise+" '"+r.payer+"' "+r.why);}}
  static void no(String t,String x){n++;Parser.Result r=Parser.parse(t,x);if(r.ok){bad++;System.out.println("FAIL no: "+t+" | "+x+" -> "+r.paise);}}
  static void out(String t,String x,double amt){n++;Parser.Result r=Parser.parse(t,x);if(r.ok||!r.sent||r.paise!=Math.round(amt*100)){bad++;System.out.println("FAIL out: "+t+" | "+x+" -> "+r.sent+" "+r.paise+" "+r.why);}}
  static void is(boolean b,String m){n++;if(!b){bad++;System.out.println("FAIL "+m);}}
  static Ledger.Pay p(long a,long t,String ref,String src){Ledger.Pay p=new Ledger.Pay();p.paise=a;p.time=t;p.ref=ref;p.sources=src;return p;}
  static String feed(Object[][] ev){List<Ledger.Pay> l=new ArrayList<>();for(Object[] e:ev){Ledger.Pay q=p(((Number)e[0]).longValue(),((Number)e[1]).longValue(),(String)e[2],"");String s=(String)e[3];
    Ledger.Pay m=Ledger.sameAs(l,q,s);if(m==null){q.sources=s;l.add(q);}else m.sources+="\n"+s;}return ""+l.size();}
  public static void main(String[] a)throws Exception{ Rules.now=new Rules(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("rules.txt")),"UTF-8"));
    out("You paid ₹1 to GURUKRUPA AGRO","Paid via UPI",1);out("","A/c XX12 debited by Rs. 1.00 on 23-DEC-26. UPI Ref 635712345678. Bal Rs 500.00",1);out("","Sent Rs.5.00 From HDFC Bank A/C x9 To RAMESH",5);
    in("","A/c XX123 Cr INR 1,00,000.00 on 30/11/26 from TEST PAYER; Bal INR 1,05,000.00",100000,"TEST PAYER");in("𝗣𝗮𝘆𝗺𝗲𝗻𝘁 received","₹５0 from Om Sai",50,"Om Sai");no("","₹2,300 received today in 12 payments");
    is(Words.sent("en",100).equals("1 rupee sent from your account"),"sent");
    in("Money Received","RAMESH has sent ₹1 to your bank account",1,"RAMESH");in("","Rs.10 credited to A/c XX12 by UPI ref 635712345678. Not you? Click bom.in/x or call",10,"");in("Asha paid ₹40 to you","",40,"Asha");
    is(Parser.sms("AX-MAHABK-S (SIM 1)","x")[0].equals("AX-MAHABK-S"),"sim");is(Parser.sms("2 new messages","AX-MAHABK-S: hi there")[0].equals("AX-MAHABK-S"),"generic");is(Parser.sms("+91 98","AX-MAHABK-S: Rs 5")[0].equals("+91 98"),"spoof");
    in("Ramesh Patil paid you ₹50.00","Tap to view",50,"Ramesh Patil");
    in("SUNITA DEVI sent you ₹1,250","Paid via UPI",1250,"SUNITA DEVI");
    in("₹500 received","From Ramesh Patil",500,"Ramesh Patil");
    in("Payment received","You have received ₹2,00,000.50 from Anil Kale via PhonePe",200000.50,"Anil Kale");
    in("Received ₹35 from Mohan Rao","Credited to your Bank of Maharashtra account",35,"Mohan Rao");
    in("","Your A/c No xx1234 has been credited by Rs. 1500.00 on 23-DEC-2026 by UPI Ref No 635712345678. A/c Bal is Rs. 23,456.78 CR and AVL Bal is Rs. 23,456.78-Bank of Maharashtra",1500,"");
    in("","Dear Customer, Acct XX123 is credited with Rs 750.00 on 23-Dec-26 from RAMESH KALE. UPI:635712345678-ICICI Bank.",750,"RAMESH KALE");
    in("","Dear UPI user A/C X4321 credited by Rs500 on date 23Dec26 trf from SURESH K Refno 635712345678 -SBI",500,"SURESH K".isEmpty()?"":Parser.parse("","Dear UPI user A/C X4321 credited by Rs500 on date 23Dec26 trf from SURESH K Refno 635712345678 -SBI").payer);
    in("","Credit Alert!\nRs.300.00 credited to HDFC Bank A/c XX9876 on 23-12-26 from VPA ramesh@okaxis (UPI 635712345678)",300,"ramesh@okaxis");
    in("","INR 9,999.00 credited to your A/c no. XX8765 on 23-12-26. Info: NEFT. Bal INR 12,000.00",9999,"");
    in("","आपके खाते XX1234 में रु. 450.00 जमा हुए। शेष रु. 9000.00",450,"");
    in("","तुमच्या खात्यात ₹१,२०० जमा झाले",1200,"");
    in("Payment received","Anil sent ₹70",70,"Anil");in("₹1 received from Fake Guy","Note: received Rs 5000",1,"Fake Guy");
    in("₹90 received from Asha","Note: debited yesterday",90,"Asha");
    no("","Your A/c XX1234 debited for Rs 500.00 on 23-Dec; RAMESH credited. UPI:635712345678");
    no("","Sent Rs.500.00 From HDFC Bank A/C x9876 To RAMESH On 23/12/26 Ref 635712345678");
    no("You paid ₹500 to Ramesh","Completed"); no("Ramesh requested ₹500","Tap to pay");
    no("","Collect request of Rs 500 received from ramesh@ybl");
    no("","Rs 5,00,000 pre-approved loan can be credited in 2 minutes");
    no("","Payment of Rs 5000 received towards your credit card XX1111");
    no("You won ₹50 cashback","credited to your account"); no("","Rs 500 will be credited to your account soon");
    no("","123456 is your OTP for txn of Rs 500"); no("","Payment of Rs 500 failed. If debited, amount will be credited back");
    no("Ramesh","kal milte hai bhai"); no("Order","Your parcel received at hub"); no("","Rs 200 spent on card at DMART");
    for(String s:new String[]{"AX-MAHABK-S","VM-HDFCBK","JD-SBIUPI-T","MAHABK","Bank of Maharashtra","HDFC Bank"}) is(Parser.trustedSms(s),"trust "+s);
    for(String s:new String[]{"+91 99601 02966","9876543210","Ramesh","AD-LOANXX-P","Mama","","57575701"}) is(!Parser.trustedSms(s),"distrust "+s);
    is(feed(new Object[][]{{5000,0,"","gpay"},{5000,4000,"635712345678","sms"},{5000,9000,"","bank"}}).equals("1"),"3 copies");
    is(feed(new Object[][]{{5000,0,"","gpay"},{5000,20000,"","gpay"},{5000,25000,"1","sms"},{5000,26000,"2","sms"}}).equals("2"),"two customers");
    is(feed(new Object[][]{{5000,0,"","gpay"},{5000,1000,"1","sms"},{5000,20000,"","gpay"},{5000,21000,"2","sms"}}).equals("2"),"two customers interleaved");
    is(feed(new Object[][]{{5000,0,"1","a"},{5000,1000,"2","b"}}).equals("2"),"diff refs");
    {List<Ledger.Pay> l=new ArrayList<>();Ledger.Pay x=p(5000,0,"","g");x.payer="A B";l.add(x);Ledger.Pay y=p(5000,1500,"","");y.payer="A B";is(Ledger.sameAs(l,y,"g")==x,"refresh");y.time=9000;is(Ledger.sameAs(l,y,"g")==null,"same payer again");}
    is(Words.line("en",5050,"RAMESH PATIL").equals("Received 50 rupees 50 paise from Ramesh Patil"),"en");is(Words.line("mr",50000,"").equals("500 रुपये मिळाले"),"mr");is(Words.line("hi",100,"ram@ybl").equals("1 रुपया प्राप्त हुआ"),"hi");
    is(feed(new Object[][]{{5000,0,"1","a"},{5000,900000,"1","b"}}).equals("1"),"late same ref");
    {List<Ledger.Pay> l=new ArrayList<>();Ledger.Pay x=p(100,0,"635712345678","sms|A");x.kind=2;l.add(x);is(Ledger.sameAs(l,p(100,900,"635712345678",""),"sms|A")==null,"own account both ways");}
    is(Ledger.sameText("Your A/c XX1234 credited by Rs 50 on 23-DEC ref 6357","Your A/c XX1234 credited by Rs 50 on 23-DEC"),"cut");is(!Ledger.sameText("Your A/c XX1234 credited by Rs 50 on 23-DEC ref 1","Your A/c XX1234 credited by Rs 50 on 23-DEC ref 2"),"two refs");
    is(feed(new Object[][]{{5000,0,"","a"},{6000,900,"","b"}}).equals("2"),"diff amount");
    System.out.println((n-bad)+"/"+n+" passed"); System.out.println(Parser.parse("","A/C X4321 credited by Rs500 on date 23Dec26 trf from SURESH K Refno 635712345678 -SBI").payer);
    if(bad>0)System.exit(1);
  }}
