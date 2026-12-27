package name.ulbricht.streams.model;

import java.util.List;

/// A person of the sample data.
///
/// @param name the name
/// @param age  the age in years
/// @param city where the person lives
/// @param pets the pets, possibly none
public record Person(String name, int age, String city, List<Pet> pets) {

    /// The sample data: some persons have no pet, others several.
    public static final List<Person> SAMPLES = List.of(
            new Person("Anna", 34, "Berlin", new Pet("Mia", Species.CAT, 3), new Pet("Rex", Species.DOG, 5)),
            new Person("Ben", 17, "Hamburg", new Pet("Hoppel", Species.RABBIT, 2)),
            new Person("Clara", 52, "Berlin"),
            new Person("David", 41, "Köln", new Pet("Luna", Species.CAT, 7), new Pet("Bello", Species.DOG, 9),
                    new Pet("Coco", Species.BIRD, 1)),
            new Person("Emma", 29, "Hamburg", new Pet("Felix", Species.CAT, 4)),
            new Person("Finn", 12, "Köln"),
            new Person("Greta", 67, "Köln", new Pet("Minka", Species.CAT, 11)),
            new Person("Hugo", 45, "Hamburg", new Pet("Kira", Species.DOG, 6), new Pet("Nemo", Species.FISH, 1)));

    /// Copies the list of pets.
    public Person {
        pets = List.copyOf(pets);
    }

    private Person(final String name, final int age, final String city, final Pet... pets) {
        this(name, age, city, List.of(pets));
    }
}
