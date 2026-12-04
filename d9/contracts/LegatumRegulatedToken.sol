// SPDX-License-Identifier: MIT
pragma solidity ^0.8.39;

import {ERC20} from "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";

/// @notice Fictitious testnet token. No personal data is stored on-chain.
contract LegatumRegulatedToken is ERC20, AccessControl {
    bytes32 public constant OPERATOR_ROLE = keccak256("OPERATOR_ROLE");
    mapping(address => bool) public approved;
    mapping(address => bytes2) public jurisdiction;
    mapping(address => uint64) public unlockedAt;
    mapping(address => uint256) public maximumBalance;
    mapping(bytes2 => mapping(bytes2 => bool)) public jurisdictionAllowed;
    mapping(bytes32 => bool) public processedOperation;

    error WalletNotApproved();
    error HoldingPeriodActive(uint64 until);
    error ConcentrationLimit();
    error JurisdictionBlocked();
    error OperationAlreadyProcessed();
    error InvalidOperation();

    event WalletConfigured(address indexed wallet, bool approved, bytes2 jurisdiction,
        uint64 unlockedAt, uint256 maximumBalance);
    event JurisdictionPairConfigured(bytes2 indexed from, bytes2 indexed to, bool allowed);
    event SuccessionSettled(bytes32 indexed operationId, address indexed from,
        address indexed to, uint256 amount);
    event RedemptionRecorded(bytes32 indexed operationId, address indexed from, uint256 amount);

    constructor(string memory name_, string memory symbol_, address admin)
        ERC20(name_, symbol_)
    {
        if (admin == address(0)) revert InvalidOperation();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
        _grantRole(OPERATOR_ROLE, admin);
    }

    function configureWallet(address wallet, bool isApproved, bytes2 country,
        uint64 unlockTime, uint256 limit) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (wallet == address(0) || (isApproved && country == bytes2(0))) revert InvalidOperation();
        approved[wallet] = isApproved;
        jurisdiction[wallet] = country;
        unlockedAt[wallet] = unlockTime;
        maximumBalance[wallet] = limit;
        emit WalletConfigured(wallet, isApproved, country, unlockTime, limit);
    }

    function configureJurisdictionPair(bytes2 from, bytes2 to, bool allowed)
        external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (from == bytes2(0) || to == bytes2(0)) revert InvalidOperation();
        jurisdictionAllowed[from][to] = allowed;
        emit JurisdictionPairConfigured(from, to, allowed);
    }

    function issue(address to, uint256 amount) external onlyRole(OPERATOR_ROLE) {
        if (amount == 0) revert InvalidOperation();
        _mint(to, amount);
    }

    function settleSuccession(bytes32 operationId, address from, address to, uint256 amount)
        external onlyRole(OPERATOR_ROLE) {
        if (operationId == bytes32(0) || amount == 0 || processedOperation[operationId]) {
            if (processedOperation[operationId]) revert OperationAlreadyProcessed();
            revert InvalidOperation();
        }
        processedOperation[operationId] = true;
        _transfer(from, to, amount);
        emit SuccessionSettled(operationId, from, to, amount);
    }

    /// @dev Burning tokens is only the on-chain leg; fiat payout is outside this contract.
    function recordRedemption(bytes32 operationId, address from, uint256 amount)
        external onlyRole(OPERATOR_ROLE) {
        if (operationId == bytes32(0) || amount == 0 || processedOperation[operationId]) {
            if (processedOperation[operationId]) revert OperationAlreadyProcessed();
            revert InvalidOperation();
        }
        processedOperation[operationId] = true;
        _burn(from, amount);
        emit RedemptionRecorded(operationId, from, amount);
    }

    function _update(address from, address to, uint256 amount) internal override {
        if (from != address(0)) {
            if (!approved[from]) revert WalletNotApproved();
            if (block.timestamp < unlockedAt[from]) revert HoldingPeriodActive(unlockedAt[from]);
        }
        if (to != address(0)) {
            if (!approved[to]) revert WalletNotApproved();
            if (from != address(0) && !jurisdictionAllowed[jurisdiction[from]][jurisdiction[to]])
                revert JurisdictionBlocked();
            if (balanceOf(to) + amount > maximumBalance[to]) revert ConcentrationLimit();
        }
        super._update(from, to, amount);
    }
}
