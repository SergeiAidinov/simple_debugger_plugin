package target_debug;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Person {
	
	static String generalInfo = "just person";
	private final String name;
	private String surname;
	private int mqm = 42;
	private Person friend;
	private int[] intArray = {1, 2, 3};
	private List<String> favoriteAuthors = List.of("Gogol", "Dickens");
	private final Map<Object, Object> nullMap = new HashMap<Object, Object>();
	private final List<Object> nullList = new ArrayList<Object>();
	private final Set<Object> nullSet = new HashSet<Object>();
	
	public Person(String name, String surname) {
		super();
		this.name = name;
		this.surname = surname;
		nullMap.put(null, Integer.valueOf(42));
		nullMap.put(Integer.valueOf(42), null);
		nullMap.put(Integer.valueOf(43), "Forty two");
		nullList.add(null);
		nullList.add("Seventeen nine");
		nullList.add(79);
		nullSet.add(null);
		nullSet.add("plugin");
	}
	public String getName() {
		return name;
	}
	public String getSurname() {
		return surname;
	}
	
	public Person getFriend() {
		return friend;
	}
	public void setFriend(Person friend) {
		this.friend = friend;
	}
	public void introduceYourself() {
		System.out.println("I am " + name + " " + surname);
	}
	
}
