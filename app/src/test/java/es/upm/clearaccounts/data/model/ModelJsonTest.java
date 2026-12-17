package es.upm.clearaccounts.data.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.junit.Test;

/**
 * Comprueba que los modelos de data/model deserializan correctamente
 * los objetos JSON definidos en el contrato del backend.
 */
public class ModelJsonTest {

    private final Gson gson = new Gson();

    @Test
    public void deserializesUser() {
        String json = "{\"id\":7,\"name\":\"Ana\",\"email\":\"ana@example.com\","
                + "\"avatarUrl\":\"images/3fa1c2.jpg\",\"updatedAt\":1765000000000}";

        User user = gson.fromJson(json, User.class);

        assertEquals(7L, user.getId());
        assertEquals("Ana", user.getName());
        assertEquals("ana@example.com", user.getEmail());
        assertEquals("images/3fa1c2.jpg", user.getAvatarUrl());
        assertEquals(1765000000000L, user.getUpdatedAt());
    }

    @Test
    public void deserializesCategory() {
        String json = "{\"id\":2,\"name\":\"Restaurantes\","
                + "\"iconUrl\":\"images/categories/restaurants.png\","
                + "\"colorHex\":\"#E07A5F\",\"sortOrder\":2}";

        Category category = gson.fromJson(json, Category.class);

        assertEquals(2L, category.getId());
        assertEquals("Restaurantes", category.getName());
        assertEquals("images/categories/restaurants.png", category.getIconUrl());
        assertEquals("#E07A5F", category.getColorHex());
        assertEquals(2, category.getSortOrder());
    }

    @Test
    public void deserializesGroupAndMember() {
        String groupJson = "{\"id\":3,\"name\":\"Viaje a Sevilla\",\"type\":\"TRIP\","
                + "\"imageUrl\":null,\"inviteCode\":\"482913\",\"createdBy\":7,"
                + "\"createdAt\":1765000000000,\"updatedAt\":1765000000000,\"deleted\":false}";
        String memberJson = "{\"groupId\":3,\"userId\":9,"
                + "\"joinedAt\":1765000000000,\"updatedAt\":1765000000000}";

        Group group = gson.fromJson(groupJson, Group.class);
        GroupMember member = gson.fromJson(memberJson, GroupMember.class);

        assertEquals(3L, group.getId());
        assertEquals("Viaje a Sevilla", group.getName());
        assertEquals(GroupType.TRIP, group.getType());
        assertNull(group.getImageUrl());
        assertEquals("482913", group.getInviteCode());
        assertEquals(7L, group.getCreatedBy());
        assertFalse(group.isDeleted());

        assertEquals(3L, member.getGroupId());
        assertEquals(9L, member.getUserId());
        assertEquals(1765000000000L, member.getJoinedAt());
    }

    @Test
    public void deserializesGroupCoOwnerWithValueNullAndMissing() {
        String prefix = "{\"id\":3,\"name\":\"Casa\",\"type\":\"HOME\",\"imageUrl\":null,"
                + "\"inviteCode\":\"482913\",\"createdBy\":7,";
        String suffix = "\"createdAt\":1765000000000,\"updatedAt\":1765000000000,\"deleted\":false}";

        Group withCoOwner = gson.fromJson(prefix + "\"coOwnerId\":9," + suffix, Group.class);
        Group nullCoOwner = gson.fromJson(prefix + "\"coOwnerId\":null," + suffix, Group.class);
        // Un servidor antiguo no envía el campo: debe quedar en null, no en 0.
        Group missingCoOwner = gson.fromJson(prefix + suffix, Group.class);

        assertEquals(Long.valueOf(9L), withCoOwner.getCoOwnerId());
        assertNull(nullCoOwner.getCoOwnerId());
        assertNull(missingCoOwner.getCoOwnerId());
    }

    @Test
    public void deserializesSharedExpense() {
        String json = "{\"id\":41,\"groupId\":3,\"createdBy\":7,\"payerId\":7,\"categoryId\":2,"
                + "\"concept\":\"Cena\",\"description\":null,\"amountCents\":12000,"
                + "\"date\":\"2026-12-01\",\"paymentMethod\":\"CARD\","
                + "\"receiptUrl\":\"images/9be2d0.jpg\",\"splitType\":\"EQUAL\","
                + "\"splits\":["
                + "{\"userId\":7,\"amountCents\":6000,\"percentBp\":null},"
                + "{\"userId\":9,\"amountCents\":6000,\"percentBp\":5000}"
                + "],\"createdAt\":1765000000000,\"updatedAt\":1765000000000,\"deleted\":false}";

        Expense expense = gson.fromJson(json, Expense.class);

        assertEquals(41L, expense.getId());
        assertEquals(Long.valueOf(3L), expense.getGroupId());
        assertTrue(expense.isShared());
        assertEquals(12000L, expense.getAmountCents());
        assertEquals("2026-12-01", expense.getDate());
        assertEquals(PaymentMethod.CARD, expense.getPaymentMethod());
        assertEquals(SplitType.EQUAL, expense.getSplitType());
        assertEquals(2, expense.getSplits().size());
        assertEquals(7L, expense.getSplits().get(0).getUserId());
        assertNull(expense.getSplits().get(0).getPercentBp());
        assertEquals(Integer.valueOf(5000), expense.getSplits().get(1).getPercentBp());
    }

    @Test
    public void personalExpenseReturnsEmptySplitsList() {
        String json = "{\"id\":42,\"groupId\":null,\"createdBy\":7,\"payerId\":7,\"categoryId\":1,"
                + "\"concept\":\"Supermercado\",\"description\":\"Compra semanal\",\"amountCents\":3550,"
                + "\"date\":\"2026-12-02\",\"paymentMethod\":\"BIZUM\","
                + "\"receiptUrl\":null,\"splitType\":null,\"splits\":null,"
                + "\"createdAt\":1765000000000,\"updatedAt\":1765000000000,\"deleted\":false}";

        Expense expense = gson.fromJson(json, Expense.class);

        assertFalse(expense.isShared());
        assertNull(expense.getGroupId());
        assertNull(expense.getSplitType());
        assertTrue(expense.getSplits().isEmpty());
    }

    @Test
    public void deserializesSettlement() {
        String json = "{\"id\":5,\"groupId\":3,\"fromUserId\":9,\"toUserId\":7,"
                + "\"amountCents\":3000,\"date\":\"2026-12-03\",\"note\":null,"
                + "\"createdBy\":9,\"createdAt\":1765000000000,"
                + "\"updatedAt\":1765000000000,\"deleted\":false}";

        Settlement settlement = gson.fromJson(json, Settlement.class);

        assertEquals(5L, settlement.getId());
        assertEquals(3L, settlement.getGroupId());
        assertEquals(9L, settlement.getFromUserId());
        assertEquals(7L, settlement.getToUserId());
        assertEquals(3000L, settlement.getAmountCents());
        assertEquals("2026-12-03", settlement.getDate());
        assertNull(settlement.getNote());
        assertFalse(settlement.isDeleted());
    }
}
