package target_debug;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class TargetImpl implements Target {
	
	private String world = " world";
	private Person person1 = new Person("Sergei", "Aidinov");
	private Person person2 = new Person("Ethan", "Caldwell");
	
	Map<String, Person> fieldPersonsMap = Map.of("Sergei", person1,
			"Ethan", person2);
	Set<Integer> longIntegerSet = compileSet();
	private final TestDataProvider testDataProvider = new TestDataProvider();
	Map<Integer, Tourist> touristMap = testDataProvider.getMapOfTourists();
	Set<Tourist> touristSet = testDataProvider.getListOfTourists().stream().collect(Collectors.toSet());
	List<Tourist> touristList = testDataProvider.getListOfTourists();
	private Tourist justTourist = touristMap.get(0);
	private int[] simpleArray = {1, 2, 3};
	private Map<Integer, Integer> emptyMap = Map.of();
	private Set<String> emptySet = Collections.EMPTY_SET;
	private List<String> emptyList = Collections.EMPTY_LIST;
	private final Map<Object, Object> nullMap = new HashMap<Object, Object>();
	private final List<Object> nullList = new ArrayList<Object>();
	private final Set<Object> nullSet = new HashSet<Object>();
	
	public TargetImpl() {
		nullMap.put(null, Integer.valueOf(42));
		nullMap.put(Integer.valueOf(42), null);
		nullMap.put(Integer.valueOf(43), "Forty two");
		nullList.add(null);
		nullList.add("Seventeen nine");
		nullList.add(79);
		nullSet.add(null);
		nullSet.add("plugin");
	}

	@Override
	public void work() {
		System.out.println(this.getClass() + " started");
		System.out.println(person1);
		System.out.println(person2);
		person1.setFriend(person2);
		person2.setFriend(person1);
		System.out.println(person1.getClass() == person2.getClass());
		System.out.println(person1.generalInfo);
		System.out.println(person2.generalInfo);
		person1.introduceYourself();
		person2.introduceYourself();
		Map<String, Person> persons = Map.of("Sergei", person1,
				"Ethan", person2);
		List<Person> personList = List.of(person1, person2);
		Set<Person> personSet = Set.of(person1, person2);
		System.out.println("CouCou!");
		persons.entrySet().stream().forEach(e -> System.out.println(e));
		
		for (int i = 0; i < 50_000_000; i++) {
			System.out.println(i);
			sayHello(i);
			try {
				Thread.currentThread().sleep(1000);
			} catch (InterruptedException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}
	}

	private void sayHello(int i) {
		String message = " Hello ";
		System.out.println(i + " " + message + world + LocalDateTime.now() + " from " + this.getClass());
	}
	
	private String saySomeThing(String word) {
		return word;
	}
	
	private Set<Integer> compileSet() {
		Set<Integer> set = new HashSet();
		for (int i = -32768; i < 32768; i++) {
			set.add(new Integer(i));
		}
		return set;
	}
	
	

}
