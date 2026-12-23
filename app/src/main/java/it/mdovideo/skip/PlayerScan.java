package it.mdovideo.skip;

import java.util.ArrayDeque;

/** Read one child at a time. Parents are borrowed from the caller's visited list. */
final class PlayerScan<T> {
    interface Read<T> { T child(T parent,int index); }
    private static final class Branch<T>{
        final T parent;
        final int count;
        int index;
        Branch(T parent,int count){this.parent=parent;this.count=count;}
    }
    private final ArrayDeque<Branch<T>> player=new ArrayDeque<>(),page=new ArrayDeque<>();
    private boolean priority;
    void children(T parent,int count,boolean playerRoot){
        // Preempt page siblings as soon as the player is reached. Preserve breadth
        // order inside each queue, including between controls and nested overlays.
        if(count>0)(priority||playerRoot?player:page).addLast(new Branch<>(parent,count));
    }
    boolean finishedPlayer(){return priority&&player.isEmpty()&&!page.isEmpty();}
    T next(Read<T> read){
        while(!player.isEmpty()||!page.isEmpty()){
            priority=!player.isEmpty();
            ArrayDeque<Branch<T>> queue=priority?player:page;
            Branch<T> b=queue.getFirst();
            T node=read.child(b.parent,b.index++);
            if(b.index==b.count)queue.removeFirst();
            if(node!=null)return node;
        }
        return null;
    }
}
