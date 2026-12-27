package name.ulbricht.streams.model;

/// A pet of the sample data.
///
/// @param name    the name
/// @param species the species
/// @param age     the age in years
public record Pet(String name, Species species, int age) {
}
