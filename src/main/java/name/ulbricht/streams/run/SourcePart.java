package name.ulbricht.streams.run;

/// A part of the source of a parallel stream. Splitting it makes two new parts.
///
/// @param id     the number of the part; part 0 is the whole source
/// @param parent the part it was split from, or [Step#NO_PART] for the whole source
/// @param from   the position of its first element in the source
/// @param to     the position after its last element
public record SourcePart(int id, int parent, int from, int to) {
}
