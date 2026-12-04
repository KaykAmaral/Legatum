import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { network } from "hardhat";
import { stringToHex } from "viem";

describe("LegatumRegulatedToken", async () => {
  const { viem } = await network.create();
  const [admin, custody, beneficiary, outsider] = await viem.getWalletClients();
  const BR = stringToHex("BR", { size: 2 });
  const FR = stringToHex("FR", { size: 2 });
  const id = stringToHex("operation-1", { size: 32 });

  async function setup() {
    const token = await viem.deployContract("LegatumRegulatedToken", ["Legatum fictício", "LGT", admin.account.address]);
    await token.write.configureWallet([custody.account.address, true, BR, 0n, 1_000n]);
    await token.write.configureWallet([beneficiary.account.address, true, FR, 0n, 100n]);
    await token.write.configureJurisdictionPair([BR, FR, true]);
    await token.write.issue([custody.account.address, 100n]);
    return token;
  }

  it("settles once and emits a technical operation id", async () => {
    const token = await setup();
    await token.write.settleSuccession([id, custody.account.address, beneficiary.account.address, 30n]);
    assert.equal(await token.read.balanceOf([beneficiary.account.address]), 30n);
    assert.equal(await token.read.processedOperation([id]), true);
    await assert.rejects(token.write.settleSuccession([id, custody.account.address, beneficiary.account.address, 30n]));
    assert.equal(await token.read.balanceOf([beneficiary.account.address]), 30n);
  });

  it("blocks an unapproved wallet on every transfer path", async () => {
    const token = await setup();
    await assert.rejects(token.write.settleSuccession([id, custody.account.address, outsider.account.address, 1n]));
    await assert.rejects(token.write.transfer([outsider.account.address, 1n], { account: custody.account }));
    await token.write.approve([admin.account.address, 1n], { account: custody.account });
    await assert.rejects(token.write.transferFrom([custody.account.address, outsider.account.address, 1n]));
    assert.equal(await token.read.processedOperation([id]), false);
  });

  it("enforces holding period, concentration and jurisdiction", async () => {
    const token = await setup();
    const now = (await (await viem.getPublicClient()).getBlock()).timestamp;
    await token.write.configureWallet([custody.account.address, true, BR, now + 1000n, 1_000n]);
    await assert.rejects(token.write.settleSuccession([id, custody.account.address, beneficiary.account.address, 1n]));
    await token.write.configureWallet([custody.account.address, true, BR, 0n, 1_000n]);
    await token.write.configureWallet([beneficiary.account.address, true, FR, 0n, 10n]);
    await assert.rejects(token.write.settleSuccession([id, custody.account.address, beneficiary.account.address, 11n]));
    await token.write.configureWallet([beneficiary.account.address, true, FR, 0n, 100n]);
    await token.write.configureJurisdictionPair([BR, FR, false]);
    await assert.rejects(token.write.settleSuccession([id, custody.account.address, beneficiary.account.address, 1n]));
    assert.equal(await token.read.balanceOf([beneficiary.account.address]), 0n);
    assert.equal(await token.read.processedOperation([id]), false);
  });

  it("restricts rule changes and records redemption separately from fiat payout", async () => {
    const token = await setup();
    await assert.rejects(token.write.configureJurisdictionPair([BR, FR, false], { account: outsider.account }));
    await token.write.recordRedemption([id, custody.account.address, 20n]);
    assert.equal(await token.read.balanceOf([custody.account.address]), 80n);
    await assert.rejects(token.write.recordRedemption([id, custody.account.address, 20n]));
  });
});
