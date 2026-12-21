package com.todo.pocket;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

final class StageRules {
    static final int FULL = 10000;
    static final long HOUR = 3600000L, DAY = 24 * HOUR;
    static int equalPart(int position,int total) {
        return FULL / total + (position < FULL % total ? 1 : 0);
    }
    static int parseWeight(String input) {
        try {
            String text=input.trim();
            if(!text.matches("[0-9]+([.,][0-9]{1,2})?")) return -1;
            int val=new BigDecimal(text.replace(',','.')).movePointRight(2).intValueExact();
            return val>=0 && val<=FULL ? val : -1;
        } catch(ArithmeticException | NumberFormatException e) { return -1; }
    }
    static String percent(int value) { return BigDecimal.valueOf(value,2).stripTrailingZeros().toPlainString(); }
    static boolean validWeights(List<Integer> weights) {
        long sum=0;
        for(int v:weights) { if(v<0 || v>FULL)return false; sum+=v; }
        return !weights.isEmpty() && sum==FULL;
    }
    static boolean urgent(long due,long now) { return due>now && due-now<DAY; }
    static boolean overdue(long due,long now) { return due>0 && now>=due; }
    static String hoursLabel(long due,long now) {
        long remaining=due-now;
        return remaining<HOUR?"<1 小时":(remaining/HOUR)+" 小时";
    }
    static List<StageStore.Step> visible(List<StageStore.Step> steps,long now) {
        List<StageStore.Step> dated=new ArrayList<>(), selected=new ArrayList<>();
        StageStore.Step first=null;
        for(StageStore.Step s:steps) if(!s.done) {
            if(first==null) first=s;
            if(s.due>0) dated.add(s);
        }
        dated.sort((a,b)->Long.compare(a.due,b.due));
        if(dated.isEmpty()) {
            if(first!=null) selected.add(first);
        } else {
            for(StageStore.Step s:dated) if(overdue(s.due,now) || urgent(s.due,now)) selected.add(s);
            if(selected.isEmpty() || (!urgent(selected.get(selected.size()-1).due,now) && selected.size()<dated.size()))
                selected.add(dated.get(selected.size()));
        }
        return selected;
    }
}

