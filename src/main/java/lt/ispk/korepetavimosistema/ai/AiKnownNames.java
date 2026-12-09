package lt.ispk.korepetavimosistema.ai;

/** Names from actual authenticated source participants, not arbitrary name recognition. */
final class AiKnownNames {
    private AiKnownNames() { }
    static java.util.List<String> of(lt.ispk.korepetavimosistema.model.User... users) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (var user : users) {
            if (user == null) { continue; }
            for (String name : new String[]{user.getFirstName(), user.getLastName()}) {
                if (name != null && name.strip().length() >= 2) { names.add(name.strip()); }
            }
        }
        return java.util.List.copyOf(names);
    }
}
