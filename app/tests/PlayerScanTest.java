package it.mdovideo.skip;
public class PlayerScanTest {
    public static void main(String[] args){
        for(boolean priority:new boolean[]{true,false}){
            PlayerScan<String> q=new PlayerScan<>();
            int[] reads={0};
            PlayerScan.Read<String> read=(parent,index)->{
                reads[0]++;
                if(parent.equals("page"))return new String[]{"player",null,"related"}[index];
                return parent.equals("player")?"controls":"badge";
            };
            q.children("page",3,false);
            if(!"player".equals(q.next(read))||reads[0]!=1)throw new AssertionError("eager reads");
            q.children("player",1,priority);
            if(!priority&&!"related".equals(q.next(read)))throw new AssertionError("normal order");
            if(!"controls".equals(q.next(read)))throw new AssertionError("player priority");
            q.children("controls",1,false);
            if(q.finishedPlayer())throw new AssertionError("missed nested control");
            if(!"badge".equals(q.next(read)))throw new AssertionError("nested player");
            if(q.finishedPlayer()!=priority)throw new AssertionError("player boundary");
            if(priority&&(reads[0]!=3||!"related".equals(q.next(read))))throw new AssertionError("resume page");
            if(q.next(read)!=null||reads[0]!=5)throw new AssertionError("duplicate or lost node");
        }
    }
}
