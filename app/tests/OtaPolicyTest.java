package it.mdovideo.skip;
public class OtaPolicyTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        check(OtaPolicy.download(true,false,54,55));
        check(!OtaPolicy.download(false,false,54,55));
        check(!OtaPolicy.download(true,true,54,55));
        check(!OtaPolicy.download(true,false,54,54));
        check(!OtaPolicy.offer(false,true,false,0,55));
        check(!OtaPolicy.offer(false,true,true,55,55));
        check(!OtaPolicy.offer(false,false,true,0,55));
        check(OtaPolicy.offer(true,false,true,55,55));
        check(OtaPolicy.offer(false,true,true,55,56));
        check(OtaPolicy.matches(54,55,55,"a","a","h","h"));
        check(!OtaPolicy.matches(54,55,55,"a","b","h","h"));
        check(!OtaPolicy.matches(54,55,55,"a","a","h","j"));
        check(!OtaPolicy.matches(54,55,56,"a","a","h","h"));
        check(!OtaPolicy.matches(54,53,53,"a","a","h","h"));
    }
}
