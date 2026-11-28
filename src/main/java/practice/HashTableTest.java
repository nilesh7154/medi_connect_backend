package practice;

import java.util.HashMap;

public class HashTableTest {

    public static void main(String[] args) {

        HashMap<String,Integer> map = new HashMap<>();

        map.put("hi",9);
        map.put("mom",8);
        map.put("d",6);
        map.put("foo",3);
        map.put("ach",4);
        map.put("cbba",5);
        map.put("edf",7);

        System.out.println(map);
    }
}
