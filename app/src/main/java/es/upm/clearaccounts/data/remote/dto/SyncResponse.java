package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupMember;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.User;

/**
 * Respuesta de GET /api/sync?since=... . Tendrá todos los datos modificados desde la fecha indicada
 * Todos los getters de listas devuelven una lista vacía si el servidor omitió o envió null.
 */
public final class SyncResponse {

    @SerializedName("serverTime")
    private final long serverTime;

    @SerializedName("users")
    @Nullable
    private final List<User> users;

    @SerializedName("categories")
    @Nullable
    private final List<Category> categories;

    @SerializedName("groups")
    @Nullable
    private final List<Group> groups;

    @SerializedName("members")
    @Nullable
    private final List<GroupMember> members;

    @SerializedName("expenses")
    @Nullable
    private final List<Expense> expenses;

    @SerializedName("settlements")
    @Nullable
    private final List<Settlement> settlements;

    public SyncResponse(long serverTime, @Nullable List<User> users,
            @Nullable List<Category> categories, @Nullable List<Group> groups,
            @Nullable List<GroupMember> members, @Nullable List<Expense> expenses,
            @Nullable List<Settlement> settlements) {
        this.serverTime = serverTime;
        this.users = users;
        this.categories = categories;
        this.groups = groups;
        this.members = members;
        this.expenses = expenses;
        this.settlements = settlements;
    }

    /** Devuelve la hora del servidor en ms UTC para usarla como since en la siguiente sincronización. */
    public long getServerTime() {
        return serverTime;
    }

    /** Devuelve los usuarios actualizados como lista inmutable. */
    public List<User> getUsers() {
        return safeList(users);
    }

    /** Devuelve las categorías como lista inmutable. */
    public List<Category> getCategories() {
        return safeList(categories);
    }

    /** Devuelve los grupos actualizados o borrados como lista inmutable. */
    public List<Group> getGroups() {
        return safeList(groups);
    }

    /** Devuelve los miembros de grupo actualizados como lista inmutable. */
    public List<GroupMember> getMembers() {
        return safeList(members);
    }

    /** Devuelve los gastos actualizados o borrados como lista inmutable. */
    public List<Expense> getExpenses() {
        return safeList(expenses);
    }

    /** Devuelve las liquidaciones actualizadas o borradas como lista inmutable. */
    public List<Settlement> getSettlements() {
        return safeList(settlements);
    }

    private static <T> List<T> safeList(@Nullable List<T> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }

        return Collections.unmodifiableList(list);
    }
}
